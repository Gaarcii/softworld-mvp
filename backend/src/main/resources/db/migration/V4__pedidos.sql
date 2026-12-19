-- Módulo pedidos: pedidos, líneas, reservas e historial de transiciones (HU-01, HU-02, contrato §5, §6 y §9, ADR-005).

CREATE TABLE pedido (
    id                     bigint GENERATED ALWAYS AS IDENTITY,
    -- Código público del pedido (PED-0180). Lo calcula PostgreSQL a partir del id y nunca se trunca.
    codigo                 text GENERATED ALWAYS AS ('PED-' || lpad(id::text, greatest(4, length(id::text)), '0')) STORED,
    -- UUID que genera la PWA una sola vez. Su unicidad es la base de la idempotencia (contrato §9.1, R4-01).
    id_origen              uuid         NOT NULL,
    cliente_id             bigint       NOT NULL,
    estado                 varchar(20)  NOT NULL DEFAULT 'PENDIENTE_RESERVA',
    creado_por             bigint       NOT NULL,
    -- Cuándo lo registró el comercial en la PWA. Informativa (contrato §5).
    fecha_creacion_cliente timestamptz,
    -- Cuándo lo guardó el servidor. Es la fecha que cuenta.
    fecha_registro         timestamptz  NOT NULL DEFAULT now(),
    fecha_ultimo_cambio    timestamptz  NOT NULL DEFAULT now(),
    -- Solo en pedidos rechazados (contrato §7.7).
    motivo                 varchar(200),
    -- Bloqueo optimista (contrato §9.2).
    version                integer      NOT NULL DEFAULT 0,

    CONSTRAINT pk_pedido PRIMARY KEY (id),
    CONSTRAINT uq_pedido_codigo UNIQUE (codigo),
    CONSTRAINT uq_pedido_id_origen UNIQUE (id_origen),
    CONSTRAINT fk_pedido_cliente FOREIGN KEY (cliente_id) REFERENCES cliente (id),
    CONSTRAINT fk_pedido_creado_por FOREIGN KEY (creado_por) REFERENCES usuario (id),
    CONSTRAINT ck_pedido_estado CHECK (estado IN ('PENDIENTE_RESERVA', 'CONFIRMADO', 'RECHAZADO')),
    CONSTRAINT ck_pedido_motivo CHECK (
        (estado = 'RECHAZADO' AND motivo IS NOT NULL AND char_length(motivo) BETWEEN 5 AND 200)
        OR (estado <> 'RECHAZADO' AND motivo IS NULL)
    )
);

-- Transiciones del pedido (contrato §6.1): nace en PENDIENTE_RESERVA y solo sale de ahí. CONFIRMADO y RECHAZADO son finales.
-- Es un trigger porque un CHECK solo ve la fila nueva, no el estado del que viene.
-- Solo protege la columna estado: historial, reservas, stock y version los mantiene el servicio en su transacción (ADR-005).
CREATE FUNCTION comprobar_transicion_pedido() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.estado <> 'PENDIENTE_RESERVA' THEN
            RAISE EXCEPTION 'tg_pedido_estado_inicial: un pedido no puede crearse en estado %', NEW.estado
                USING ERRCODE = 'check_violation', CONSTRAINT = 'tg_pedido_estado_inicial';
        END IF;
    -- Un UPDATE que deja el mismo estado es válido: JPA puede incluir la columna aunque no haya cambiado.
    ELSIF NEW.estado <> OLD.estado AND OLD.estado <> 'PENDIENTE_RESERVA' THEN
        RAISE EXCEPTION 'tg_pedido_transicion: % es un estado final y no puede pasar a %', OLD.estado, NEW.estado
            USING ERRCODE = 'check_violation', CONSTRAINT = 'tg_pedido_transicion';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER tg_pedido_estado_inicial
    BEFORE INSERT ON pedido
    FOR EACH ROW EXECUTE FUNCTION comprobar_transicion_pedido();

CREATE TRIGGER tg_pedido_transicion
    BEFORE UPDATE OF estado ON pedido
    FOR EACH ROW EXECUTE FUNCTION comprobar_transicion_pedido();

CREATE TABLE linea_pedido (
    id          bigint GENERATED ALWAYS AS IDENTITY,
    pedido_id   bigint  NOT NULL,
    -- 1, 2, 3... dentro del pedido. El máximo de 50 líneas (supuesto S-37) lo valida la API.
    numero      integer NOT NULL,
    producto_id bigint  NOT NULL,
    cantidad    integer NOT NULL,

    CONSTRAINT pk_linea_pedido PRIMARY KEY (id),
    CONSTRAINT uq_linea_pedido_numero UNIQUE (pedido_id, numero),
    -- Un producto no se repite en el mismo pedido (contrato §7.5, regla 2).
    CONSTRAINT uq_linea_pedido_producto UNIQUE (pedido_id, producto_id),
    CONSTRAINT fk_linea_pedido_pedido FOREIGN KEY (pedido_id) REFERENCES pedido (id),
    CONSTRAINT fk_linea_pedido_producto FOREIGN KEY (producto_id) REFERENCES producto (id),
    CONSTRAINT ck_linea_pedido_numero CHECK (numero >= 1),
    -- Contrato §7.5, regla 3.
    CONSTRAINT ck_linea_pedido_cantidad CHECK (cantidad BETWEEN 1 AND 9999)
);

-- Una reserva por línea (D-03). Su producto y su cantidad son los de la línea. Cambia siempre con su pedido.
CREATE TABLE reserva (
    id              bigint GENERATED ALWAYS AS IDENTITY,
    -- Código público de la reserva (RES-0301).
    codigo          text GENERATED ALWAYS AS ('RES-' || lpad(id::text, greatest(4, length(id::text)), '0')) STORED,
    linea_pedido_id bigint      NOT NULL,
    estado          varchar(10) NOT NULL DEFAULT 'PENDIENTE',

    CONSTRAINT pk_reserva PRIMARY KEY (id),
    CONSTRAINT uq_reserva_codigo UNIQUE (codigo),
    -- No se puede reservar dos veces la misma línea (contrato §9.2).
    CONSTRAINT uq_reserva_linea_pedido UNIQUE (linea_pedido_id),
    CONSTRAINT fk_reserva_linea_pedido FOREIGN KEY (linea_pedido_id) REFERENCES linea_pedido (id),
    CONSTRAINT ck_reserva_estado CHECK (estado IN ('PENDIENTE', 'CONFIRMADA', 'RECHAZADA'))
);

-- Historial de cambios de estado del pedido: el control «registro de transición» (doc. cliente UT4 §9, contrato §5).
CREATE TABLE transicion (
    id              bigint GENERATED ALWAYS AS IDENTITY,
    pedido_id       bigint       NOT NULL,
    -- Nulo en la creación del pedido.
    estado_anterior varchar(20),
    estado_nuevo    varchar(20)  NOT NULL,
    usuario_id      bigint       NOT NULL,
    -- Rol con el que actuó el usuario.
    rol             varchar(20)  NOT NULL,
    fecha           timestamptz  NOT NULL DEFAULT now(),
    motivo          varchar(200),
    -- Enlaza la transición con su línea de log (contrato §5 y §10, R4-02).
    correlation_id  uuid         NOT NULL,

    CONSTRAINT pk_transicion PRIMARY KEY (id),
    CONSTRAINT fk_transicion_pedido FOREIGN KEY (pedido_id) REFERENCES pedido (id),
    CONSTRAINT fk_transicion_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    -- Solo las transiciones del contrato (§6.1), cada una con su rol: crea COMERCIAL y decide ALMACEN.
    -- El IS NOT NULL es necesario: con estado_anterior nulo, la comparación daría NULL y un CHECK acepta NULL.
    CONSTRAINT ck_transicion_permitida CHECK (
        (estado_anterior IS NULL AND estado_nuevo = 'PENDIENTE_RESERVA' AND rol = 'COMERCIAL')
        OR (estado_anterior IS NOT NULL AND estado_anterior = 'PENDIENTE_RESERVA'
            AND estado_nuevo IN ('CONFIRMADO', 'RECHAZADO') AND rol = 'ALMACEN')
    )
);
