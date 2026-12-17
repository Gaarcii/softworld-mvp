-- Módulo clientes: ficha del cliente con su identificador común (REQ-01, contrato §5, ADR-005).

CREATE TABLE cliente (
    id       bigint GENERATED ALWAYS AS IDENTITY,
    -- Identificador común y autorizado del cliente (CLI-0007). Lo calcula PostgreSQL a partir del id y nunca se trunca.
    codigo   text GENERATED ALWAYS AS ('CLI-' || lpad(id::text, greatest(4, length(id::text)), '0')) STORED,
    -- No es único: dos empresas pueden llamarse igual. Lo que identifica al cliente es el código.
    nombre   varchar(150) NOT NULL,
    -- Contacto: solo en la ficha (GET /clientes/{id}) y nunca en los logs (contrato §10). Opcional.
    telefono varchar(20),
    email    varchar(254),
    -- Solo se pueden hacer pedidos a clientes activos (contrato §5).
    estado   varchar(10)  NOT NULL DEFAULT 'ACTIVO',

    CONSTRAINT pk_cliente PRIMARY KEY (id),
    CONSTRAINT uq_cliente_codigo UNIQUE (codigo),
    CONSTRAINT ck_cliente_estado CHECK (estado IN ('ACTIVO', 'INACTIVO'))
);
