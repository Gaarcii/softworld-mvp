-- Módulo catálogo: productos y su stock (contrato §5 y §9.1, supuesto S-36, ADR-005 decisión 2).

CREATE TABLE producto (
    id             bigint GENERATED ALWAYS AS IDENTITY,
    -- Código único del producto (PRD-0042). Lo calcula PostgreSQL a partir del id y nunca se trunca.
    codigo         text GENERATED ALWAYS AS ('PRD-' || lpad(id::text, greatest(4, length(id::text)), '0')) STORED,
    descripcion    varchar(200) NOT NULL,
    -- Unidad en la que se pide (ud, caja...). Las cantidades son enteros en esta unidad (contrato §3).
    unidad         varchar(20)  NOT NULL,
    estado         varchar(10)  NOT NULL DEFAULT 'ACTIVO',
    -- Sin valor por defecto: el script de datos debe dar el stock de cada producto de forma explícita.
    stock_fisico   integer      NOT NULL,
    -- Suma de las reservas PENDIENTE y CONFIRMADA. Solo lo cambia este módulo (retener y liberar).
    -- disponible = stock_fisico - stock_retenido, y no se guarda.
    stock_retenido integer      NOT NULL DEFAULT 0,

    CONSTRAINT pk_producto PRIMARY KEY (id),
    CONSTRAINT uq_producto_codigo UNIQUE (codigo),
    CONSTRAINT ck_producto_estado CHECK (estado IN ('ACTIVO', 'INACTIVO')),
    CONSTRAINT ck_producto_stock_fisico_no_negativo CHECK (stock_fisico >= 0),
    CONSTRAINT ck_producto_stock_retenido_no_negativo CHECK (stock_retenido >= 0),
    -- Red de seguridad: nunca se retiene más de lo que hay, aunque falle la comprobación del código (contrato §9.1).
    CONSTRAINT ck_producto_stock_retenido_maximo CHECK (stock_retenido <= stock_fisico)
);
