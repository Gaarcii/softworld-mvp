-- Módulo acceso: usuarios nominativos y sus roles (REQ-06, contrato §4, ADR-005).

CREATE TABLE usuario (
    id              bigint GENERATED ALWAYS AS IDENTITY,
    -- Código público del contrato (USR-003). Lo calcula PostgreSQL a partir del id y nunca se trunca (USR-12345).
    codigo          text GENERATED ALWAYS AS ('USR-' || lpad(id::text, greatest(3, length(id::text)), '0')) STORED,
    -- Lo que se escribe en el login (comercial03). En minúsculas para que no haya dos cuentas que solo cambian en mayúsculas.
    nombre_usuario  varchar(50)  NOT NULL,
    nombre          varchar(100) NOT NULL,
    -- Hash de la contraseña (nunca la contraseña).
    contrasena_hash varchar(100) NOT NULL,
    -- Vigencia de la cuenta (supuesto S-40). Un usuario inactivo no puede entrar.
    activo          boolean      NOT NULL DEFAULT true,

    CONSTRAINT pk_usuario PRIMARY KEY (id),
    CONSTRAINT uq_usuario_codigo UNIQUE (codigo),
    CONSTRAINT uq_usuario_nombre_usuario UNIQUE (nombre_usuario),
    CONSTRAINT ck_usuario_nombre_usuario_minusculas CHECK (nombre_usuario = lower(nombre_usuario))
);

-- Un usuario puede tener varios roles: el login devuelve una lista (contrato §7.2).
CREATE TABLE usuario_rol (
    usuario_id bigint      NOT NULL,
    rol        varchar(20) NOT NULL,

    CONSTRAINT pk_usuario_rol PRIMARY KEY (usuario_id, rol),
    CONSTRAINT fk_usuario_rol_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id),
    CONSTRAINT ck_usuario_rol_rol CHECK (rol IN ('COMERCIAL', 'ALMACEN', 'ADMINISTRACION', 'SOPORTE', 'OPERACION'))
);
