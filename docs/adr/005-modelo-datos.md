# ADR-005: Modelo físico de datos del MVP (esquema inicial)

- Estado: Aceptada
- Fecha: 2026-12-17
- Requisitos relacionados: R4-01, R4-05, R4-09, REQ-06, REQ-10
- Relacionado: `docs/api/contrato-api.md` (§3, §5, §6, §9, §14, D-03, D-04, D-07), ADR-001, ADR-004

## Contexto
El contrato de la API fija los recursos, sus campos, los estados y las reglas de idempotencia y concurrencia, pero no
cómo se guardan. La documentación del cliente de UT4 (§7) da las entidades mínimas: Cliente, Producto, Pedido, Reserva,
Incidencia y Usuario/rol. Este ADR fija el modelo físico (tablas, claves y restricciones) que crean las migraciones
Flyway de `backend/src/main/resources/db/migration`.

Las decisiones 3 y 4 afectan al alcance y se tomaron sin reunión, para no bloquear el desarrollo antes del 19/12.
Si alguien del equipo no está de acuerdo, se abre un PR que cambie este ADR.

## Decisiones

### 1. Identificadores: id interno + código legible
Cada tabla de negocio tiene un `id bigint` autogenerado (clave primaria y destino de las claves ajenas) y una columna
`codigo` única, derivada del `id`, con el formato del contrato (§3): `CLI-0007`, `PRD-0042`, `PED-0180`, `RES-0301`,
`USR-003`. La API solo expone el `codigo`; el `id` interno nunca sale del backend.

- El código no se trunca al pasar de 9.999 (`PED-10000`): no se usa `lpad` con longitud fija, que corta los números largos.
- El script de datos sintéticos no inventa códigos. Para que el pedido número 180 sea `PED-0180` (DEF-DAM-01), tiene que
  partir de una base de datos recién creada e insertar los pedidos en orden y sin fallos: una inserción fallida o deshecha
  también consume un número de la secuencia. El script debe comprobar al terminar que `PED-0180` es el pedido esperado.
- Responde al «identificador autorizado» de Cliente y al «código único» de Producto que pide el cliente (UT4, §7),
  y al problema de UT1: identificar al cliente del pedido sin ambigüedad (UT1, §8.4).

Alternativa descartada: el código como clave primaria de texto. JPA necesitaría un generador a medida y las claves
ajenas serían cadenas.

### 2. Stock retenido como columna de `producto`
`producto` tiene `stock_fisico` (supuesto S-36) y `stock_retenido`, con `CHECK (0 <= stock_retenido <= stock_fisico)`.
`disponible` no se guarda: es `stock_fisico - stock_retenido`.

- Retener es un `UPDATE` atómico que solo se aplica si hay disponible
  (`... WHERE stock_fisico - stock_retenido >= :cantidad`). Si no actualiza ninguna fila, la respuesta es `STOCK_INSUFICIENTE`.
  Dos pedidos simultáneos no pueden dejar `disponible` por debajo de 0, y el `CHECK` es la red de seguridad (contrato §9.1).
- Respeta ADR-001: el módulo `pedidos` llama a `catalogo` (retener y liberar) y no toca la tabla `producto`.

Alternativa descartada: calcular el retenido sumando las reservas. Obliga a `catalogo` a leer la tabla `reserva`,
que es de `pedidos`, y rompe ADR-001.

### 3. Incidencia: sin tabla en la v1
La entidad Incidencia (ID, cliente, pedido opcional, estado; doc. cliente UT4 §7) entra en el modelo conceptual y lógico
de la memoria (apartado 8), pero **no tiene tabla en la v1**.

- REQ-10 (UT1, *Won't*) deja fuera del MVP la unificación de SupportPortal, que es donde viven las incidencias.
- El contrato (§14) deja HU-04 fuera de la v1: es solo prototipo navegable.
- ADR-001 no tiene módulo para incidencias, y el caso no define sus estados (habría que inventarlos).
- El material teórico de UT4 (§19) separa el modelo conceptual y lógico del físico, así que la entidad puede
  estar en el modelo sin existir todavía su tabla.

**Qué implica:**
- El script de datos sintéticos genera las 35 incidencias de la documentación del cliente como datos del prototipo
  navegable de HU-04, fuera de la base de datos.
- Cuando HU-04 entre en el código, se añade un módulo `soporte` a ADR-001 y una migración nueva que solo añade la tabla
  (compatible con la versión anterior, R4-05).

### 4. Vigencia del usuario: `activo`
El cliente define Usuario/rol con «ID, perfil, permisos, vigencia» (UT4, §7). El contrato no la menciona.

- `usuario.activo boolean not null default true`. Un usuario inactivo no puede entrar.
- El login responde igual que con credenciales incorrectas (`401 CREDENCIALES_INCORRECTAS`), para no revelar qué
  cuentas existen (contrato §7.2). No cambia la API.
- **Supuesto S-40:** la vigencia se representa como activo/inactivo, sin fechas. Se valida con la política de
  seguridad de Dirección (igual que S-34).

Los roles van en una tabla aparte (`usuario_rol`), porque el login devuelve una lista de roles (contrato §7.2).
Los permisos de cada rol son la matriz del contrato (§4.3) y viven en el código, no en tablas.

## Reglas del contrato que aplica el esquema
- `pedido.id_origen` UUID con `UNIQUE` (§9.1, R4-01).
- `pedido.version` para el bloqueo optimista (§9.2).
- `CHECK` de los estados del pedido (§6.1), de la reserva (§6.2), de cliente y producto (`ACTIVO`/`INACTIVO`) y de los 5 roles (§4.2).
- Línea: cantidad entre 1 y 9.999 y sin producto repetido en el mismo pedido (§7.5, reglas 2 y 3).
- Una reserva por línea, con `UNIQUE` sobre la línea (D-03). Su producto y su cantidad son los de la línea.
- `pedido.motivo` de 5 a 200 caracteres, obligatorio solo si el estado es `RECHAZADO` (§7.7).
- Transiciones de `pedido.estado` (§6.1), con un trigger: un pedido solo se puede insertar en `PENDIENTE_RESERVA`, y
  `CONFIRMADO` y `RECHAZADO` son finales (riesgo «Manipulación de pedido», doc. cliente UT4 §9). Un `CHECK` no basta,
  porque solo ve la fila nueva y no el estado anterior. El trigger mira una sola fila y no cambia datos.
- Historial (`transicion`) con `estado_anterior` nulo en la creación y `correlation_id` (§5). Solo admite las
  transiciones de §6.1 con su rol: `nulo → PENDIENTE_RESERVA` (`COMERCIAL`) y
  `PENDIENTE_RESERVA → CONFIRMADO | RECHAZADO` (`ALMACEN`).
- Fechas en `timestamptz` (§3, UTC).

**Reglas que no están en la base de datos**, a propósito:
- El máximo de 50 líneas (supuesto S-37): lo valida la API, porque el supuesto puede cambiar con el piloto.
- Que cada cambio de estado del pedido lleve su historial, el cambio de sus reservas, el del stock y el de `version`, y que
  el historial coincida con el estado real del pedido: lo garantiza la transacción del servicio (§6.1) y lo prueban HU-01
  y HU-02. En la base de datos exigiría triggers que miran varias tablas, también de otro módulo (ADR-001).
- Que el historial no se modifique: el contrato lo exige «por la API», que no tiene operaciones para ello.
- Índices de búsqueda: con el volumen del prototipo (180 pedidos) no aportan nada medible. Si una medida de REQ-01 o
  REQ-08 lo pide, se añaden con una migración nueva.

**No se guarda:** `disponible` (se calcula), `clienteNombre` (lo da el servicio de `clientes`, ADR-001), el estado de
sincronización (solo en la PWA, D-02) ni precios o importes (§3).

## Organización de las migraciones
Una migración por módulo de ADR-001, para que se vea de quién es cada tabla:
`V1__acceso.sql`, `V2__clientes.sql`, `V3__catalogo.sql` y `V4__pedidos.sql`.
Las claves ajenas entre módulos (por ejemplo, de una línea de pedido a `producto`) son restricciones de integridad de la
base de datos. No contradicen ADR-001, que prohíbe leer las tablas de otro módulo desde el código.

## Consecuencias
- (+) La unicidad de `id_origen`, el stock no negativo y las transiciones del estado del pedido los garantiza PostgreSQL,
  no solo el código. Los tests de las migraciones (ADR-004) comprueban cada restricción por separado y en secuencia.
- (+) Cada módulo es dueño de sus tablas, como pide ADR-001.
- (−) `stock_retenido` es un dato derivado: debe coincidir con la suma de las reservas `PENDIENTE` y `CONFIRMADA`.
  Mitigación: los tests de integración de HU-01 y HU-02 (ver «Pruebas pendientes»).
- (−) El trigger también afecta al script de datos: un pedido confirmado o rechazado se inserta en `PENDIENTE_RESERVA` y
  después se actualiza.
- (−) Sin tabla de incidencias, la HU-04 real necesita una migración más cuando entre.

## Pruebas pendientes
SETUP-04 solo prueba el esquema. Estas pruebas necesitan los servicios y son condición para cerrar cada historia.
Las de HU-01 están hechas en `CrearPedidoTest` (23/12/2026); quedan las de HU-02.

| Historia | Prueba |
|---|---|
| HU-01 | Dos pedidos simultáneos sobre el mismo producto, con stock para uno solo: uno se crea, el otro recibe `STOCK_INSUFICIENTE` y `disponible` no baja de 0 (§9.1) |
| HU-01 | Tras crear, `stock_retenido` es la suma de las reservas `PENDIENTE` y `CONFIRMADA`, y el historial tiene la creación |
| HU-02 | El mismo cuadre tras confirmar y tras rechazar |
| HU-02 | Al confirmar y al rechazar cambian a la vez el pedido, todas sus reservas, el stock (solo al rechazar), `version` y el historial; si algo falla, no cambia nada (§6.1) |

## Nota para el registro de coherencia
UT3 (§9.3) activaba la sincronización «solo para los comerciales del piloto», es decir, por usuario. El 15/12 se decidió
un interruptor global en el fichero de configuración de la PWA (contrato §6.3, R4-11). Por eso `usuario` no tiene una
columna para activar la sincronización. Este cambio debe anotarse en el apartado 3 de la memoria.
