-- Datos sintéticos para desarrollo, pruebas y demo (R4-09). Uso y casos preparados: scripts/README.md.
--
-- 12 usuarios, 60 clientes, 120 productos, 180 pedidos y 240 líneas (doc. cliente UT4 §7). Todo es inventado.
-- Siempre genera lo mismo: no usa valores al azar ni la fecha actual. Solo cambia el hash de la contraseña.
-- Va en una sola transacción: si algo falla, la base de datos se queda como estaba.
--
-- Variables de psql:
--   contrasena  obligatoria. La de todas las cuentas de prueba. No está escrita aquí para no subir credenciales (R4-10).
--   reiniciar   opcional (reiniciar=si). BORRA todos los datos y los vuelve a crear. Sin ella, si hay datos, no hace nada.

\set ON_ERROR_STOP on
\if :{?contrasena}
\else
  \warn 'Falta la contraseña de las cuentas de prueba: añade -v contrasena=la-que-quieras'
  -- Un error a propósito, para que psql termine con código distinto de 0.
  DO $$ BEGIN RAISE EXCEPTION 'No se ha cargado nada'; END $$;
\endif
\if :{?reiniciar}
\else
  \set reiniciar no
\endif

BEGIN;
SET LOCAL client_min_messages = warning;
SET LOCAL timezone = 'Europe/Madrid';

SELECT set_config('datos.contrasena', :'contrasena', true) AS c, set_config('datos.reiniciar', :'reiniciar', true) AS r \gset _

DO $$
BEGIN
    IF octet_length(current_setting('datos.contrasena')) NOT BETWEEN 8 AND 72 THEN
        RAISE EXCEPTION 'La contraseña debe tener entre 8 y 72 bytes (BCrypt ignora el resto, ADR-006)';
    END IF;
    IF current_setting('datos.reiniciar') <> 'si' AND (
            EXISTS (SELECT FROM usuario) OR EXISTS (SELECT FROM cliente)
            OR EXISTS (SELECT FROM producto) OR EXISTS (SELECT FROM pedido)) THEN
        RAISE EXCEPTION 'La base de datos ya tiene datos. Para BORRARLOS y empezar de cero, añade -v reiniciar=si';
    END IF;
END $$;

-- Reinicia también los contadores: los códigos salen del id, y el pedido 180 tiene que ser PED-0180 (ADR-005).
TRUNCATE transicion, reserva, linea_pedido, pedido, producto, cliente, usuario_rol, usuario RESTART IDENTITY;

-- ---------------------------------------------------------------------------------------------------------------------
-- Usuarios (12)
-- ---------------------------------------------------------------------------------------------------------------------

-- pgcrypto calcula el BCrypt. Va en un esquema temporal que se borra al final, para no dejar nada fuera de Flyway.
CREATE SCHEMA datos_sinteticos;
CREATE EXTENSION pgcrypto SCHEMA datos_sinteticos;

CREATE TEMP TABLE cuenta (n int, nombre_usuario text, nombre text, rol text, activo boolean) ON COMMIT DROP;
INSERT INTO cuenta VALUES
    ( 1, 'comercial01',      'Comercial Ficticio Uno',      'COMERCIAL',      true),
    ( 2, 'comercial02',      'Comercial Ficticio Dos',      'COMERCIAL',      true),
    ( 3, 'comercial03',      'Comercial Ficticio Tres',     'COMERCIAL',      true),
    ( 4, 'comercial04',      'Comercial Ficticio Cuatro',   'COMERCIAL',      true),
    ( 5, 'comercial05',      'Comercial Ficticio Cinco',    'COMERCIAL',      true),
    ( 6, 'almacen01',        'Almacén Ficticio Uno',        'ALMACEN',        true),
    ( 7, 'almacen02',        'Almacén Ficticio Dos',        'ALMACEN',        true),
    ( 8, 'almacen03',        'Almacén Ficticio Tres',       'ALMACEN',        true),
    ( 9, 'administracion01', 'Administración Ficticia Uno', 'ADMINISTRACION', true),
    (10, 'soporte01',        'Soporte Ficticio Uno',        'SOPORTE',        true),
    (11, 'operacion01',      'Operación Ficticia Uno',      'OPERACION',      true),
    -- Cuenta dada de baja: no puede entrar aunque la contraseña sea correcta (S-40).
    (12, 'comercial06',      'Comercial Ficticio Seis',     'COMERCIAL',      false);

INSERT INTO usuario (nombre_usuario, nombre, contrasena_hash, activo)
SELECT nombre_usuario, nombre,
       datos_sinteticos.crypt(current_setting('datos.contrasena'), datos_sinteticos.gen_salt('bf', 10)), activo
FROM cuenta ORDER BY n;

INSERT INTO usuario_rol (usuario_id, rol)
SELECT u.id, c.rol FROM cuenta c JOIN usuario u USING (nombre_usuario);

-- ---------------------------------------------------------------------------------------------------------------------
-- Clientes (60)
-- ---------------------------------------------------------------------------------------------------------------------

-- CLI-0007 es «Talleres Ficticios del Norte», el del contrato. CLI-0060 se llama igual que CLI-0007 a propósito.
-- El teléfono no puede existir (empieza por 000) y example.com está reservado para ejemplos.
INSERT INTO cliente (nombre, telefono, email, estado)
SELECT CASE WHEN i = 60 THEN 'Talleres Ficticios del Norte'
            ELSE (ARRAY['Talleres Ficticios', 'Suministros Inventados', 'Ferretería Imaginaria', 'Carpintería Ficticia',
                        'Reformas Simuladas', 'Instalaciones Ficticias', 'Almacenes Imaginarios',
                        'Construcciones Inventadas', 'Electricidad Simulada', 'Fontanería Ficticia',
                        'Jardinería Imaginaria', 'Climatización Inventada'])[(i + 5) % 12 + 1]
                 || ' ' || (ARRAY['del Norte', 'del Sur', 'del Este', 'del Oeste', 'del Centro'])[(i - 1) / 12 + 1]
       END,
       -- Algunos sin teléfono y otros sin correo: el contacto es opcional.
       CASE WHEN i % 15 <> 4 THEN '000 000 ' || lpad(i::text, 3, '0') END,
       CASE WHEN i % 20 <> 9 THEN 'cliente' || lpad(i::text, 4, '0') || '@example.com' END,
       CASE WHEN i IN (13, 26, 39, 52) THEN 'INACTIVO' ELSE 'ACTIVO' END
FROM generate_series(1, 60) i ORDER BY i;

-- ---------------------------------------------------------------------------------------------------------------------
-- Productos (120): 20 familias con 6 medidas. PRD-0042 es «Tornillo M6 caja 100», el del contrato.
-- ---------------------------------------------------------------------------------------------------------------------

-- El stock se calcula al final, cuando se sabe cuánto retienen los pedidos.
INSERT INTO producto (descripcion, unidad, estado, stock_fisico)
SELECT replace(f.plantilla, '#', m.medida), f.unidad,
       CASE WHEN (f.n - 1) * 6 + m.orden IN (100, 110, 120) THEN 'INACTIVO' ELSE 'ACTIVO' END, 0
FROM (VALUES
    ( 1, 'Tuerca # caja 100',              'caja',   ARRAY['M3', 'M4', 'M5', 'M6', 'M8', 'M10']),
    ( 2, 'Arandela plana # caja 200',      'caja',   ARRAY['M3', 'M4', 'M5', 'M6', 'M8', 'M10']),
    ( 3, 'Broca para metal # mm',          'ud',     ARRAY['2', '3', '4', '5', '6', '8']),
    ( 4, 'Broca para madera # mm',         'ud',     ARRAY['4', '5', '6', '8', '10', '12']),
    ( 5, 'Llave fija # mm',                'ud',     ARRAY['8', '10', '12', '13', '17', '19']),
    ( 6, 'Llave Allen # mm',               'ud',     ARRAY['2', '3', '4', '5', '6', '8']),
    ( 7, 'Tornillo # caja 100',            'caja',   ARRAY['M3', 'M4', 'M5', 'M8', 'M10', 'M6']),
    ( 8, 'Taco de nailon # mm bolsa 50',   'bolsa',  ARRAY['5', '6', '8', '10', '12', '14']),
    ( 9, 'Cinta aislante #',               'rollo',  ARRAY['negra', 'azul', 'roja', 'verde', 'blanca', 'gris']),
    (10, 'Guantes de trabajo talla #',     'par',    ARRAY['6', '7', '8', '9', '10', '11']),
    (11, 'Manguera de riego # m',          'ud',     ARRAY['10', '15', '20', '25', '30', '50']),
    (12, 'Tubo de PVC # mm',               'metro',  ARRAY['20', '25', '32', '40', '50', '63']),
    (13, 'Codo de PVC # mm',               'ud',     ARRAY['20', '25', '32', '40', '50', '63']),
    (14, 'Cable eléctrico # mm²',          'metro',  ARRAY['1,5', '2,5', '4', '6', '10', '16']),
    (15, 'Bombilla LED # W',               'ud',     ARRAY['5', '7', '9', '11', '13', '15']),
    (16, 'Brida de nailon # mm bolsa 100', 'bolsa',  ARRAY['100', '150', '200', '250', '300', '370']),
    (17, 'Disco de corte # mm',            'ud',     ARRAY['76', '115', '125', '180', '230', '300']),
    (18, 'Lija grano # paquete 10',        'paquete', ARRAY['40', '60', '80', '120', '180', '240']),
    (19, 'Pintura plástica blanca # l',    'bote',   ARRAY['1', '2', '4', '8', '10', '15']),
    (20, 'Rodillo de pintor # cm',         'ud',     ARRAY['5', '10', '15', '18', '22', '25'])
) AS f (n, plantilla, unidad, medidas)
CROSS JOIN LATERAL unnest(f.medidas) WITH ORDINALITY AS m (medida, orden)
ORDER BY f.n, m.orden;

-- ---------------------------------------------------------------------------------------------------------------------
-- Pedidos (180): primero se decide cómo es cada uno y después se guardan en orden
-- ---------------------------------------------------------------------------------------------------------------------

CREATE TEMP TABLE plan_pedido ON COMMIT DROP AS
SELECT i,
       -- El 180 es de CLI-0007 y de comercial03. Los clientes inactivos no tienen pedidos: se usa el siguiente.
       c.cliente + (c.cliente IN (13, 26, 39, 52))::int AS cliente_id,
       (i + 2) % 5 + 1 AS comercial_id,
       i % 3 + 6 AS almacen_id,
       -- Los 24 últimos están pendientes: son la bandeja del almacén (HU-02). PED-0180 es uno de ellos (DEF-DAM-01).
       CASE WHEN i > 156 THEN 'PENDIENTE_RESERVA' WHEN i % 8 = 0 THEN 'RECHAZADO' ELSE 'CONFIRMADO' END AS estado,
       CASE WHEN i % 18 = 9 THEN 3 WHEN i % 18 IN (0, 2, 6, 13) THEN 2 ELSE 1 END AS lineas,
       -- Cinco pedidos por día laborable, entre las 9:00 y las 16:15.
       d.dia + time '09:00' + (i - 1) % 5 * interval '100 minutes' + i * 7 % 30 * interval '1 minute' AS registro
FROM generate_series(1, 180) i
CROSS JOIN LATERAL (SELECT (i * 7 + 6) % 60 + 1 AS cliente) c
JOIN (SELECT dia, row_number() OVER (ORDER BY dia) AS n
      FROM generate_series(timestamp '2026-11-03', timestamp '2026-12-22', interval '1 day') dia
      WHERE extract(isodow FROM dia) < 6) d ON d.n = (i - 1) / 5 + 1;

-- Todos nacen en PENDIENTE_RESERVA: el esquema no admite otra cosa.
-- idOrigen previsible (el de PED-0180 acaba en 180), para poder probar el reenvío (PC-02).
INSERT INTO pedido (id_origen, cliente_id, creado_por, fecha_creacion_cliente, fecha_registro, fecha_ultimo_cambio)
SELECT ('00000000-0000-4000-8000-' || lpad(i::text, 12, '0'))::uuid, cliente_id, comercial_id,
       -- Uno de cada 20 se creó sin conexión y llegó 95 minutos después (INC-01, HU-06).
       registro - CASE WHEN i % 20 = 5 THEN interval '95 minutes' ELSE interval '3 seconds' END,
       registro, registro
FROM plan_pedido ORDER BY i;

-- Las líneas evitan los productos inactivos (100, 110 y 120) y los agotados (60 y 70): se usa el siguiente.
INSERT INTO linea_pedido (pedido_id, numero, producto_id, cantidad)
SELECT i, j, CASE WHEN p.producto = 120 THEN 1 ELSE p.producto + (p.producto IN (60, 70, 100, 110))::int END,
       (i * 3 + j * 5) % 12 + 1
FROM plan_pedido
CROSS JOIN LATERAL generate_series(1, lineas) j
CROSS JOIN LATERAL (SELECT (i * 11 + j * 29) % 120 + 1 AS producto) p
ORDER BY i, j;

INSERT INTO reserva (linea_pedido_id) SELECT id FROM linea_pedido ORDER BY id;

INSERT INTO transicion (pedido_id, estado_anterior, estado_nuevo, usuario_id, rol, fecha, correlation_id)
SELECT i, NULL, 'PENDIENTE_RESERVA', comercial_id, 'COMERCIAL', registro,
       ('00000000-0000-4000-9000-' || lpad(i::text, 12, '0'))::uuid
FROM plan_pedido ORDER BY i;

-- Decisión del almacén, entre 15 y 74 minutos después.
UPDATE pedido p
SET estado = pl.estado,
    fecha_ultimo_cambio = pl.registro + (15 + pl.i * 13 % 60) * interval '1 minute',
    motivo = CASE WHEN pl.estado = 'RECHAZADO' THEN
        (ARRAY['Material dañado en el almacén', 'El recuento físico no coincide con el stock',
               'Producto retirado por el proveedor'])[pl.i / 8 % 3 + 1] END,
    version = 1
FROM plan_pedido pl
WHERE pl.i = p.id AND pl.estado <> 'PENDIENTE_RESERVA';

UPDATE reserva r
SET estado = CASE p.estado WHEN 'CONFIRMADO' THEN 'CONFIRMADA' ELSE 'RECHAZADA' END
FROM linea_pedido l JOIN pedido p ON p.id = l.pedido_id
WHERE l.id = r.linea_pedido_id AND p.estado <> 'PENDIENTE_RESERVA';

INSERT INTO transicion (pedido_id, estado_anterior, estado_nuevo, usuario_id, rol, fecha, motivo, correlation_id)
SELECT p.id, 'PENDIENTE_RESERVA', p.estado, pl.almacen_id, 'ALMACEN', p.fecha_ultimo_cambio, p.motivo,
       ('00000000-0000-4000-a000-' || lpad(p.id::text, 12, '0'))::uuid
FROM pedido p JOIN plan_pedido pl ON pl.i = p.id
WHERE p.estado <> 'PENDIENTE_RESERVA' ORDER BY p.id;

-- ---------------------------------------------------------------------------------------------------------------------
-- Stock: lo retenido sale de las reservas y el físico deja libre lo que se quiera en cada producto
-- ---------------------------------------------------------------------------------------------------------------------

UPDATE producto p
SET stock_retenido = s.retenido,
    stock_fisico = s.retenido + CASE
        WHEN p.id IN (60, 70) THEN 0                -- Agotados.
        WHEN p.id = 41 THEN 1                       -- Última unidad: dos pedidos a la vez.
        WHEN p.id = 51 THEN 2                       -- Lo que pide el ejemplo del contrato: el segundo pedido ya no cabe.
        ELSE 20 + p.id * 37 % 180 END
FROM (SELECT pr.id, coalesce(sum(l.cantidad) FILTER (WHERE r.estado <> 'RECHAZADA'), 0) AS retenido
      FROM producto pr
      LEFT JOIN linea_pedido l ON l.producto_id = pr.id
      LEFT JOIN reserva r ON r.linea_pedido_id = l.id
      GROUP BY pr.id) s
WHERE s.id = p.id;

DROP EXTENSION pgcrypto;
DROP SCHEMA datos_sinteticos;

-- ---------------------------------------------------------------------------------------------------------------------
-- Comprobaciones: si algo no cuadra, se deshace todo
-- ---------------------------------------------------------------------------------------------------------------------

DO $$
BEGIN
    ASSERT (SELECT count(*) FROM usuario) = 12, 'No hay 12 usuarios';
    ASSERT (SELECT count(*) FROM cliente) = 60, 'No hay 60 clientes';
    ASSERT (SELECT count(*) FROM producto) = 120, 'No hay 120 productos';
    ASSERT (SELECT count(*) FROM pedido) = 180, 'No hay 180 pedidos';
    ASSERT (SELECT count(*) FROM linea_pedido) = 240, 'No hay 240 líneas';
    ASSERT (SELECT count(*) FROM reserva) = 240, 'No hay una reserva por línea';

    -- Los códigos que usan el contrato y el caso.
    ASSERT EXISTS (SELECT FROM usuario WHERE codigo = 'USR-003' AND nombre_usuario = 'comercial03'), 'USR-003';
    ASSERT EXISTS (SELECT FROM cliente WHERE codigo = 'CLI-0007' AND nombre = 'Talleres Ficticios del Norte'), 'CLI-0007';
    ASSERT EXISTS (SELECT FROM producto WHERE codigo = 'PRD-0042' AND descripcion = 'Tornillo M6 caja 100'), 'PRD-0042';
    ASSERT EXISTS (SELECT FROM pedido WHERE codigo = 'PED-0180' AND estado = 'PENDIENTE_RESERVA'
                   AND id_origen = '00000000-0000-4000-8000-000000000180' AND cliente_id = 7 AND creado_por = 3), 'PED-0180';

    ASSERT NOT EXISTS (
        SELECT FROM pedido p JOIN linea_pedido l ON l.pedido_id = p.id JOIN reserva r ON r.linea_pedido_id = l.id
        WHERE r.estado <> CASE p.estado WHEN 'CONFIRMADO' THEN 'CONFIRMADA' WHEN 'RECHAZADO' THEN 'RECHAZADA'
                                        ELSE 'PENDIENTE' END), 'Hay reservas que no cuadran con su pedido';
    ASSERT NOT EXISTS (
        SELECT FROM pedido p WHERE p.estado <> (
            SELECT t.estado_nuevo FROM transicion t WHERE t.pedido_id = p.id ORDER BY t.fecha DESC, t.id DESC LIMIT 1)),
        'El historial no cuadra con el estado del pedido';
    ASSERT NOT EXISTS (
        SELECT FROM pedido p JOIN cliente c ON c.id = p.cliente_id WHERE c.estado <> 'ACTIVO'), 'Pedido de un cliente inactivo';
    ASSERT NOT EXISTS (
        SELECT FROM linea_pedido l JOIN producto p ON p.id = l.producto_id WHERE p.estado <> 'ACTIVO'),
        'Pedido de un producto inactivo';
END $$;

COMMIT;

\echo 'Datos cargados:'
SELECT (SELECT count(*) FROM usuario) AS usuarios, (SELECT count(*) FROM cliente) AS clientes,
       (SELECT count(*) FROM producto) AS productos, (SELECT count(*) FROM pedido) AS pedidos,
       (SELECT count(*) FROM linea_pedido) AS lineas,
       (SELECT count(*) FROM pedido WHERE estado = 'PENDIENTE_RESERVA') AS pendientes,
       (SELECT count(*) FROM pedido WHERE estado = 'CONFIRMADO') AS confirmados,
       (SELECT count(*) FROM pedido WHERE estado = 'RECHAZADO') AS rechazados;
