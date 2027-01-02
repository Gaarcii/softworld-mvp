# **Contrato de la API · Plataforma de pedidos SoftWorld (MVP)**

| Campo | Valor |
| :---- | :---- |
| Versión del contrato | v1 · versión 1.6 (cambios en el apartado 16) |
| Fecha | 15/12/2026 · revisado el 28/12/2026 |
| Responsable | David García Torres (desarrollo y operación) |
| Estado | Cerrado el 15/12/2026. Las decisiones del equipo que le afectan están en el apartado 15 |
| Historias cubiertas | HU-01, HU-02 y HU-06 acotada (vertical slice). Seguimiento del pedido para roles internos (HU-03 parcial) |
| Fuente de verdad técnica | Este documento. Al crear el repositorio, el backend lo publica con springdoc en `docs/api/openapi.yaml` y ese fichero, versionado con el código, pasa a ser la referencia |

## **1\. Propósito y alcance**

Este contrato define cómo se comunican la interfaz (PWA) y el backend en el flujo del pedido comercial: el comercial consulta un cliente, crea un pedido validando la disponibilidad y el almacén confirma o rechaza la reserva. Para cada operación fija la entrada, la salida, los errores, la seguridad, la idempotencia y la versión, que es lo que pide la Guía práctica UT4 (apartado 8\) y el Material teórico UT4 (apartado 15).

El contrato es independiente del lenguaje y del framework que se elijan. Solo presupone HTTP con JSON, que es lo que consume una PWA.

Queda fuera de la v1 lo que recoge el apartado 14\.

## **2\. Decisiones de diseño**

| ID | Decisión | Motivo | Alternativa descartada |
| :---- | :---- | :---- | :---- |
| D-01 | API REST sobre HTTPS con JSON, con la versión en la ruta (`/api/v1`) | Las operaciones son sobre recursos (cliente, producto, pedido) y la PWA consume HTTP de forma nativa. El Material teórico UT4 (apartado 16\) admite REST cuando encaja con los recursos | GraphQL o RPC: añaden herramientas y no resuelven ningún requisito del MVP |
| D-02 | Dos estados distintos: el **estado del pedido** (negocio, en el servidor) y el **estado de sincronización** (solo en la PWA) | R4-04 de la UT3 pedía los estados pendiente, completado y conflicto. Esos estados describen si el pedido ha llegado al servidor, no si el almacén lo ha confirmado. Con un solo campo no se puede representar «confirmado por almacén» | Un único campo con todos los estados mezclados |
| D-03 | Una reserva por línea de pedido. El almacén confirma o rechaza **todas las reservas del pedido de una vez** | La entidad Reserva tiene producto y cantidad (Documentación del cliente UT4, apartado 7), así que va por línea. Decidir por pedido evita estados parciales que el caso no describe y simplifica HU-02 | Confirmar línea a línea, con pedidos parcialmente confirmados |
| D-04 | El stock se retiene al crear el pedido, no al confirmarlo | HU-01 pide crear el pedido validando la disponibilidad. Si no se retiene, dos comerciales pueden vender la misma unidad y la validación no sirve de nada | Validar al crear y retener solo al confirmar |
| D-05 | Creación idempotente con un `idOrigen` generado por la PWA | Cumple R4-01 y REQ-03: un pedido reenviado tras un timeout o una reconexión no se duplica (INC-01, QA-03). Funciona tanto si HU-06 entra en el MVP como si no | Detectar duplicados comparando contenido |
| D-06 | Las transiciones son acciones explícitas (`confirmar-reserva`, `rechazar-reserva`), no un `PATCH` del estado | Cada acción tiene su rol autorizado y sus reglas. Un `PATCH` genérico permitiría saltar a cualquier estado (riesgo «Manipulación de pedido», Documentación del cliente UT4, apartado 9\) | `PATCH /pedidos/{id}` con el campo `estado` |
| D-07 | Las transiciones son idempotentes por estado y se protegen con bloqueo optimista | Evita la doble confirmación (Documentación del cliente UT4, apartado 7\) y permite reintentar sin miedo tras un timeout, que es el caso de DEF-DAM-01 | Bloqueo pesimista de la fila durante la decisión del almacén |
| D-08 | Errores en formato *Problem Details* (RFC 9457), con un `codigo` propio y un mensaje para la persona usuaria | Formato común para toda la API (plan de trabajo UT4-UT5). Los mensajes explican el problema y cómo recuperarse, como pide la medida M2 de la UT2 | Un formato de error distinto por operación |
| D-09 | Identificador de correlación en todas las peticiones (`X-Correlation-Id`) | DEF-DAM-01 se investiga con él. Permite seguir un pedido en los logs sin trazas distribuidas (R4-02) | Trazas distribuidas, que la UT3 descartó por no resolver ninguna necesidad |
| D-10 | El servidor es la única fuente autorizada del estado del pedido y del stock | Responde a la pregunta del comité «¿Qué dato es fuente autorizada?» (Documentación del cliente UT5, apartado 5). La interfaz nunca da por hecho un estado que el servidor no ha confirmado | Que la interfaz actualice el estado antes de recibir la respuesta |

## **3\. Convenciones**

| Elemento | Regla |
| :---- | :---- |
| URL base | `https://{host}/api/v1` |
| Formato | JSON en UTF-8. Peticiones con `Content-Type: application/json`, errores con `application/problem+json` |
| Nombres de campos | camelCase en español, con el vocabulario del caso (cliente, pedido, línea, reserva) |
| Fechas | ISO 8601 en UTC con zona: `2026-12-18T09:15:00Z` |
| Identificadores | Códigos legibles generados por el servidor: `CLI-0007`, `PRD-0042`, `PED-0180`, `USR-003`. El `idOrigen` es un UUID v4 generado por la PWA |
| Cantidades | Enteros mayores que 0, en la unidad del producto |
| Paginación | Parámetros `pagina` (desde 0\) y `tamano` (por defecto 20, máximo 100). Respuesta con `contenido`, `pagina`, `tamano`, `totalElementos` y `totalPaginas` |
| Campos desconocidos | El cliente ignora los campos que no conoce. Así, añadir un campo opcional no rompe la v1 (apartado 11\) |
| Precios e importes | No forman parte del contrato. La entidad Pedido no los incluye (Documentación del cliente UT4, apartado 7\) y la facturación queda fuera del MVP |

### **Cabeceras**

| Cabecera | Dirección | Obligatoria | Uso |
| :---- | :---- | :---- | :---- |
| `Authorization: Bearer {token}` | Petición | Sí, salvo `login` y `salud` | Autenticación nominativa |
| `X-Correlation-Id` | Petición y respuesta | Recomendada | UUID que genera la PWA por cada operación de usuario. Si falta o no es un UUID válido, lo genera el servidor (así no entra texto arbitrario en los logs). Se devuelve siempre en la respuesta y en los errores |
| `X-Intento` | Petición | No | Número de intento (1, 2, 3...) cuando la PWA reintenta. Alimenta el log de reintentos de R4-06 |
| `X-Version-Cliente` | Petición | Sí | Versión de la PWA (`1.0.0`). Permite saber qué versión del cliente provocó un error. En la v1, si falta o no tiene el formato `X.Y.Z`, la petición no se rechaza: el log registra `desconocida` |
| `Retry-After` | Respuesta | En 429 y 503 | Segundos que debe esperar el cliente antes de reintentar |

## **4\. Seguridad**

### **4.1 Autenticación**

* Cada persona entra con su propia cuenta. No hay cuentas compartidas (REQ-06, INC-04).  
* `POST /auth/login` devuelve un token firmado (JWT) de 30 minutos (supuesto S-34). La PWA lo guarda en memoria, no en `localStorage`, para reducir la exposición ante un fallo de XSS.  
* La clave de firma es un secreto: viene de una variable de entorno, nunca del repositorio (R4-10).  
* No hay refresco de token en la v1. Al caducar, la PWA pide de nuevo el acceso y, si tenía operaciones pendientes, las reenvía después con el mismo `idOrigen`.

### **4.2 Roles**

| Rol | Quién | En el vertical slice |
| :---- | :---- | :---- |
| `COMERCIAL` | Comerciales en movilidad | Sí (HU-01) |
| `ALMACEN` | Personal de almacén | Sí (HU-02) |
| `ADMINISTRACION` | Administración cliente | Solo lectura |
| `SOPORTE` | Soporte | Solo lectura |
| `OPERACION` | Cuenta técnica nominativa para la demo y la operación | Solo métricas |

Los roles salen de la matriz de permisos de la Guía práctica UT4 (apartado 10). `OPERACION` se añade para consultar las métricas en la demo sin dar ese permiso a un rol de negocio.

### **4.3 Matriz de permisos por operación**

| Operación | COMERCIAL | ALMACEN | ADMINISTRACION | SOPORTE | OPERACION |
| :---- | :---- | :---- | :---- | :---- | :---- |
| Buscar y ver clientes | Sí | No | Sí | Sí | No |
| Ver productos y disponibilidad | Sí | Sí | No | No | No |
| Crear pedido | Sí | No | No | No | No |
| Listar y ver pedidos | Solo los suyos | Todos | Todos | Todos | No |
| Ver historial de un pedido | Solo los suyos | Todos | Todos | Todos | No |
| Confirmar o rechazar la reserva | No | Sí | No | No | No |
| Ver métricas | No | No | No | No | Sí |

**Autorización por objeto.** Un comercial que pide un pedido que no es suyo recibe `404 PEDIDO_NO_ENCONTRADO`, no `403`. Así no puede averiguar qué pedidos existen recorriendo códigos (Material teórico UT4, apartado 35).

**Pruebas negativas mínimas** (Documentación del cliente UT4, apartado 9):

1. Un comercial intenta confirmar una reserva y recibe `403 ACCESO_DENEGADO`.  
2. Un comercial pide el pedido de otro comercial y recibe `404 PEDIDO_NO_ENCONTRADO`.  
3. Una petición sin token recibe `401 NO_AUTENTICADO`.

### **4.4 Límites de uso**

| Límite | Valor (supuesto S-35) | Respuesta |
| :---- | :---- | :---- |
| Intentos de acceso fallidos | 5 por cuenta en 15 minutos | `429 DEMASIADAS_PETICIONES`, con `Retry-After` |
| Peticiones por usuario | 120 por minuto | `429 DEMASIADAS_PETICIONES`, con `Retry-After` |

El límite de accesos también cuenta para usuarios que no existen, para no revelar qué cuentas hay. Mientras dura, se rechaza incluso la contraseña correcta. Un acceso correcto pone el contador a cero.

Responden al riesgo «Abuso de API» (Documentación del cliente UT4, apartado 9).

## **5\. Recursos**

Solo se exponen los campos que necesita el flujo. Los datos de contacto del cliente se muestran en la ficha, pero nunca se escriben en los logs (apartado 10).

### **Cliente**

| Campo | Tipo | Notas |
| :---- | :---- | :---- |
| `id` | string | `CLI-0007` |
| `nombre` | string |  |
| `contacto` | objeto | `telefono` y `email`. Solo en la ficha (`GET /clientes/{id}`), no en la búsqueda |
| `estado` | enum | `ACTIVO` o `INACTIVO`. Solo se pueden hacer pedidos a clientes activos |

### **Producto**

| Campo | Tipo | Notas |
| :---- | :---- | :---- |
| `id` | string | `PRD-0042` |
| `descripcion` | string |  |
| `unidad` | string | `ud`, `caja`... |
| `estado` | enum | `ACTIVO` o `INACTIVO` |
| `stockFisico` | entero | Supuesto S-36: la entidad Producto del cliente no tiene campo de stock |
| `stockRetenido` | entero | Suma de reservas en estado `PENDIENTE` o `CONFIRMADA` |
| `disponible` | entero | `stockFisico - stockRetenido`. Es lo que se valida al crear un pedido |

### **Pedido**

| Campo | Tipo | Notas |
| :---- | :---- | :---- |
| `id` | string | `PED-0180`. Lo asigna el servidor |
| `idOrigen` | UUID | Lo genera la PWA. Único en todo el sistema |
| `clienteId` | string |  |
| `clienteNombre` | string | Para que el almacén identifique el pedido sin abrir la ficha del cliente. Sin datos de contacto |
| `estado` | enum | Apartado 6.1 |
| `lineas` | lista | Cada línea con `numero`, `productoId`, `cantidad` y su `reserva` (`id` y `estado`) |
| `creadoPor` | string | Identificador del usuario (`USR-003`), no su nombre |
| `fechaCreacionCliente` | fecha | Cuándo lo registró el comercial en la PWA. Informativa |
| `fechaRegistro` | fecha | Cuándo lo guardó el servidor. Es la fecha que cuenta |
| `fechaUltimoCambio` | fecha |  |
| `motivo` | string | Solo si el estado es `RECHAZADO` |
| `version` | entero | Para el bloqueo optimista (apartado 9.2). La PWA no lo envía |

### **Transición (historial)**

| Campo | Tipo | Notas |
| :---- | :---- | :---- |
| `estadoAnterior` | enum | Nulo en la creación |
| `estadoNuevo` | enum |  |
| `usuarioId` | string | Quién hizo el cambio |
| `rol` | enum |  |
| `fecha` | fecha |  |
| `motivo` | string | Si lo hay |
| `correlationId` | UUID | Para enlazar con los logs |

Cada cambio de estado queda registrado y el historial no se puede modificar ni borrar por la API. Es el control «registro de transición» que pide la Documentación del cliente UT4 (apartado 9).

## **6\. Estados y transiciones**

### **6.1 Estado del pedido (servidor)**

```
stateDiagram-v2
    [*] --> PENDIENTE_RESERVA: crear (COMERCIAL)\nhay stock en todas las líneas
    PENDIENTE_RESERVA --> CONFIRMADO: confirmar-reserva (ALMACEN)
    PENDIENTE_RESERVA --> RECHAZADO: rechazar-reserva (ALMACEN)\ncon motivo
    CONFIRMADO --> [*]
    RECHAZADO --> [*]
```

| Desde | Acción | Quién | Hacia | Efecto en las reservas | Efecto en el stock |
| :---- | :---- | :---- | :---- | :---- | :---- |
| (nuevo) | `POST /pedidos` | COMERCIAL | `PENDIENTE_RESERVA` | Se crea una reserva `PENDIENTE` por línea | Se retiene la cantidad de cada línea |
| `PENDIENTE_RESERVA` | `confirmar-reserva` | ALMACEN | `CONFIRMADO` | Todas pasan a `CONFIRMADA` | Sigue retenido. La salida física es la preparación, que queda fuera del MVP |
| `PENDIENTE_RESERVA` | `rechazar-reserva` | ALMACEN | `RECHAZADO` | Todas pasan a `RECHAZADA` | Se libera |

Reglas:

* `CONFIRMADO` y `RECHAZADO` son estados finales. Cualquier acción sobre ellos que lleve a otro estado devuelve `409 TRANSICION_NO_PERMITIDA` con el estado actual.  
* Si se pide una acción cuyo estado de destino ya es el actual (por ejemplo, confirmar un pedido ya confirmado), la respuesta es `200` con el pedido tal como está, sin repetir el efecto ni añadir otra línea al historial. Es lo que hace seguro el reintento (apartado 9).  
* Cada transición, el cambio de las reservas, el cambio de stock y la línea de historial se guardan en una sola transacción: o se aplica todo o no se aplica nada.  
* La v1 no permite cancelar pedidos ni deshacer una confirmación (apartado 14). El paso 8 de la demo, «cerrar o revertir» (Documentación del cliente UT5, apartado 3), se demuestra con el rollback del despliegue que definió la UT3 (apartado 9.3).

### **6.2 Estado de la reserva**

`PENDIENTE` → `CONFIRMADA` o `RECHAZADA`. Las reservas no tienen operaciones propias: cambian siempre con su pedido (D-03).

### **6.3 Estado de sincronización (solo en la PWA)**

Este estado no viaja en la API ni se guarda en el servidor. Lo calcula la PWA a partir de la respuesta que recibe, y es lo que el comercial ve junto a cada pedido (REQ-04, R4-07).

| Estado de sincronización | Cuándo | Qué hace la PWA |
| :---- | :---- | :---- |
| `PENDIENTE` | El pedido está guardado en el dispositivo y el servidor todavía no ha respondido con éxito: sin red, timeout, `5xx`, `429` o `401` | Lo reintenta con el **mismo** `idOrigen` (apartado 9.3) |
| `COMPLETADO` | El servidor respondió `201` o `200` | Muestra el estado del pedido que devuelve el servidor y la hora de `fechaRegistro` |
| `CONFLICTO` | El servidor respondió `409` o `422` (o `400`, `403` o `404`, que tampoco se reintentan) | No reintenta. Explica el problema con el mensaje del error y deja que el comercial corrija y envíe un pedido **nuevo**, con otro `idOrigen` |

HU-06 entra en el MVP de forma acotada: cubre la excepción que la UT1 definió para el flujo, «pérdida de conexión durante el registro» (UT1, apartado 8.1).

* Si no hay red al guardar, el pedido queda en una cola en IndexedDB con estado de sincronización `PENDIENTE`. La PWA lo envía sola al recuperar la conexión o al abrir la app, siempre con el mismo `idOrigen`.  
* Para crear un pedido sin red, el cliente y los productos tienen que haberse consultado antes con conexión. La PWA guarda en el dispositivo solo lo consultado en la sesión, no el catálogo completo.  
* La disponibilidad no se puede validar sin conexión. Se valida al sincronizar y, si ya no hay stock, el pedido pasa a `CONFLICTO` con el mensaje de `STOCK_INSUFICIENTE`. La pantalla avisa al guardar sin red de que el pedido aún no tiene stock confirmado.  
* La cola se activa con un interruptor en el fichero de configuración de la PWA, que se puede cambiar sin generar otra versión (R4-11). Con el interruptor apagado, guardar sin red muestra un error y el pedido no pasa a la cola ni se envía solo: se queda como borrador, con su `idOrigen`, para reenviarlo a mano.  
* El pedido y su `idOrigen` se guardan en el dispositivo **antes** de enviarlo, con el interruptor encendido o apagado. Si la app se cierra sin respuesta, al volver a entrar se reenvía ese pedido y no se crea otro (INC-01).  
* La cola es de cada usuario: un pedido solo se envía con la sesión de quien lo creó.  
* Trabajar una jornada entera sin conexión, con el catálogo completo en el dispositivo, queda fuera (apartado 14).

La cola en IndexedDB sustituye a la base de datos local SQLite que nombraba REQ-09, pensada para una app Android.

## **7\. Operaciones**

### **7.1 Resumen (formato de la Guía práctica UT4, apartado 8\)**

| Contrato | Operación | Entrada | Salida | Error | Seguridad | Versión |
| :---- | :---- | :---- | :---- | :---- | :---- | :---- |
| Autenticación | `POST /auth/login` | usuario y contraseña | token, usuario y roles | 400, 401, 429 | Pública, con límite de intentos | v1 |
| Autenticación | `GET /auth/yo` | token | usuario y roles | 401 | Autenticado | v1 |
| Clientes | `GET /clientes?q=` | texto (nombre o código) | página de clientes | 400, 401, 403 | COMERCIAL, ADMINISTRACION, SOPORTE | v1 |
| Clientes | `GET /clientes/{id}` | código | ficha del cliente | 401, 403, 404 | COMERCIAL, ADMINISTRACION, SOPORTE | v1 |
| Productos | `GET /productos?q=&ids=` | texto o códigos | página de productos con disponibilidad | 400, 401, 403 | COMERCIAL, ALMACEN | v1 |
| Pedidos | `POST /pedidos` | `idOrigen`, cliente y líneas | pedido en `PENDIENTE_RESERVA` (201) o el ya existente (200) | 400, 401, 403, 409, 422, 503 | COMERCIAL. Idempotente por `idOrigen` | v1 |
| Pedidos | `GET /pedidos` | filtros | página de pedidos | 400, 401, 403 | Por rol y por propietario | v1 |
| Pedidos | `GET /pedidos/{id}` | código | pedido completo | 401, 404 | Por rol y por propietario | v1 |
| Pedidos | `GET /pedidos/{id}/historial` | código | lista de transiciones | 401, 404 | Por rol y por propietario | v1 |
| Reservas | `POST /pedidos/{id}/confirmar-reserva` | código | pedido en `CONFIRMADO` | 401, 403, 404, 409, 503 | ALMACEN. Idempotente por estado | v1 |
| Reservas | `POST /pedidos/{id}/rechazar-reserva` | código y motivo | pedido en `RECHAZADO` | 400, 401, 403, 404, 409, 503 | ALMACEN. Idempotente por estado | v1 |
| Operación | `GET /salud` | ninguna | estado del servicio | 503 | Pública, sin datos internos | v1 |
| Operación | `GET /operacion/metricas` | ninguna | métricas del flujo | 401, 403 | OPERACION | v1 |

### **7.2 Autenticación**

**`POST /auth/login`**

```json
{ "usuario": "comercial03", "contrasena": "••••••••" }
```

Respuesta `200`:

```json
{
  "token": "eyJhbGciOi...",
  "caducaEn": "2026-12-18T09:45:00Z",
  "usuario": { "id": "USR-003", "nombre": "Comercial 03", "roles": ["COMERCIAL"] }
}
```

Con credenciales incorrectas responde `401 CREDENCIALES_INCORRECTAS`, sin decir si falla el usuario o la contraseña. Una cuenta inactiva recibe la misma respuesta. `usuario` admite hasta 50 caracteres, sin distinguir mayúsculas, y `contrasena` hasta 72. La contraseña nunca aparece en logs ni en errores.

**`GET /auth/yo`** devuelve el bloque `usuario` de la respuesta anterior. La PWA lo usa al arrancar para decidir qué pantallas mostrar.

### **7.3 Clientes (REQ-01)**

**`GET /clientes?q=talleres&pagina=0&tamano=20`**

Busca por nombre (contiene, sin distinguir mayúsculas) o por código exacto. Por defecto solo devuelve clientes `ACTIVO`. `q` necesita al menos 2 caracteres, sin contar los espacios del principio y del final; si no, `400 PARAMETRO_NO_VALIDO`. El resultado va ordenado por nombre y, si coincide, por código.

```json
{
  "contenido": [
    { "id": "CLI-0007", "nombre": "Talleres Ficticios del Norte", "estado": "ACTIVO" }
  ],
  "pagina": 0, "tamano": 20, "totalElementos": 1, "totalPaginas": 1
}
```

**`GET /clientes/{id}`** devuelve la ficha con `contacto`. Si no existe, `404 CLIENTE_NO_ENCONTRADO`. Objetivo de respuesta: ficha completa en menos de 2 s en el percentil 95, con 12 usuarios simultáneos (aceptación de REQ-01 y supuesto S-39).

### **7.4 Productos y disponibilidad (paso 3 de la demo)**

**`GET /productos?q=tornillo`** o **`GET /productos?ids=PRD-0042,PRD-0051`**

```json
{
  "contenido": [
    { "id": "PRD-0042", "descripcion": "Tornillo M6 caja 100", "unidad": "caja",
      "estado": "ACTIVO", "disponible": 35 }
  ],
  "pagina": 0, "tamano": 20, "totalElementos": 1, "totalPaginas": 1
}
```

Hay que indicar `q` o `ids`, pero no los dos; si no, `400 PARAMETRO_NO_VALIDO`. La respuesta va paginada en los dos casos, ordenada por descripción y, si coincide, por código.

* `q` busca por descripción (contiene, sin distinguir mayúsculas) o por código exacto, con la misma regla de 2 caracteres que los clientes (7.3). Solo devuelve productos `ACTIVO`.  
* `ids` admite entre 1 y 100 códigos. Devuelve también los `INACTIVO`, para que la PWA pueda avisar de que un producto del borrador ya no se puede pedir. Los códigos que no existen se omiten.

El rol COMERCIAL solo ve `disponible`. El rol ALMACEN ve además `stockFisico` y `stockRetenido`; para COMERCIAL esos campos no aparecen en la respuesta. La disponibilidad que devuelve esta consulta es orientativa: la validación que cuenta es la que hace `POST /pedidos` en la misma transacción en la que retiene el stock.

### **7.5 Crear pedido (HU-01)**

**`POST /pedidos`**

```json
{
  "idOrigen": "3f9c2a1e-8b7d-4c55-9f0e-2a6b1d4e7c90",
  "clienteId": "CLI-0007",
  "fechaCreacionCliente": "2026-12-18T09:14:52Z",
  "lineas": [
    { "productoId": "PRD-0042", "cantidad": 10 },
    { "productoId": "PRD-0051", "cantidad": 2 }
  ]
}
```

`fechaCreacionCliente` es opcional; el resto de campos, obligatorios. Validaciones, en este orden:

| N.º | Regla | Error si no se cumple |
| :---- | :---- | :---- |
| 1 | `idOrigen` es un UUID válido | `400 DATOS_NO_VALIDOS` |
| 2 | Entre 1 y 50 líneas (supuesto S-37), sin repetir producto | `400 DATOS_NO_VALIDOS` |
| 3 | Cada `cantidad` es un entero entre 1 y 9.999. Un valor con decimales no se recorta: se rechaza | `400 DATOS_NO_VALIDOS` |
| 4 | Si ya existe un pedido con ese `idOrigen`, del mismo usuario y con el mismo contenido | Respuesta `200` con el pedido existente (apartado 9.1) |
| 5 | Si ya existe con ese `idOrigen` pero otro usuario o contenido distinto | `409 ID_ORIGEN_REUTILIZADO` |
| 6 | El cliente existe y está `ACTIVO` | `422 CLIENTE_NO_VALIDO` |
| 7 | Cada producto existe y está `ACTIVO` | `422 PRODUCTO_NO_VALIDO` |
| 8 | En cada línea, `cantidad <= disponible` | `409 STOCK_INSUFICIENTE`, con el detalle por línea. No se guarda nada |

Respuesta `201` (pedido nuevo), con la cabecera `Location: /api/v1/pedidos/PED-0181`:

```json
{
  "id": "PED-0181",
  "idOrigen": "3f9c2a1e-8b7d-4c55-9f0e-2a6b1d4e7c90",
  "clienteId": "CLI-0007",
  "clienteNombre": "Talleres Ficticios del Norte",
  "estado": "PENDIENTE_RESERVA",
  "lineas": [
    { "numero": 1, "productoId": "PRD-0042", "cantidad": 10,
      "reserva": { "id": "RES-0301", "estado": "PENDIENTE" } },
    { "numero": 2, "productoId": "PRD-0051", "cantidad": 2,
      "reserva": { "id": "RES-0302", "estado": "PENDIENTE" } }
  ],
  "creadoPor": "USR-003",
  "fechaCreacionCliente": "2026-12-18T09:14:52Z",
  "fechaRegistro": "2026-12-18T09:15:01Z",
  "fechaUltimoCambio": "2026-12-18T09:15:01Z",
  "version": 0
}
```

Error `409 STOCK_INSUFICIENTE`:

```json
{
  "type": "https://softworld.example/errores/stock-insuficiente",
  "title": "No hay stock suficiente",
  "status": 409,
  "codigo": "STOCK_INSUFICIENTE",
  "detail": "No hay unidades suficientes de 1 producto. Reduce la cantidad o quita la línea y vuelve a enviar el pedido.",
  "instance": "/api/v1/pedidos",
  "correlationId": "b1e0c7d2-5a44-4f1b-8f7e-0c9a3d2e6f11",
  "lineas": [ { "productoId": "PRD-0051", "solicitado": 2, "disponible": 0 } ]
}
```

### **7.6 Consultar pedidos**

**`GET /pedidos?estado=PENDIENTE_RESERVA&pagina=0&tamano=20`**

| Filtro | Uso |
| :---- | :---- |
| `estado` | Bandeja del almacén (HU-02): `PENDIENTE_RESERVA`, ordenada del más antiguo al más reciente |
| `clienteId` | Pedidos de un cliente. Si el cliente no existe, la lista sale vacía |
| `idOrigen` | Para que la PWA compruebe si un pedido llegó sin reenviarlo |
| `desde`, `hasta` | Rango de `fechaRegistro`. `desde` está incluido y `hasta` no, así dos rangos seguidos no repiten pedidos. `desde` tiene que ser anterior a `hasta`; si no, `400 PARAMETRO_NO_VALIDO` |

Un comercial solo recibe sus pedidos, aunque no lo pida en el filtro. La lista devuelve un resumen por pedido (`id`, `clienteId`, `clienteNombre`, `estado`, `numeroLineas`, `fechaRegistro`). El detalle completo está en `GET /pedidos/{id}`.

Los filtros son opcionales y se combinan: el pedido tiene que cumplir todos. Salvo en la bandeja del almacén, el orden es del más reciente al más antiguo. Un usuario con varios roles ve lo que permita el más amplio.

**`GET /pedidos/{id}`** devuelve el pedido completo, con el mismo formato que la respuesta de creación. Objetivo de respuesta: menos de 3 s en el percentil 95, con 12 usuarios simultáneos (aceptación de REQ-08 y supuesto S-39).

**`GET /pedidos/{id}/historial`** (HU-03, seguimiento). Del cambio más antiguo al más reciente. `motivo` solo aparece si lo hay.

```json
[
  { "estadoAnterior": null, "estadoNuevo": "PENDIENTE_RESERVA", "usuarioId": "USR-003",
    "rol": "COMERCIAL", "fecha": "2026-12-18T09:15:01Z", "correlationId": "7d2c..." },
  { "estadoAnterior": "PENDIENTE_RESERVA", "estadoNuevo": "CONFIRMADO", "usuarioId": "USR-008",
    "rol": "ALMACEN", "fecha": "2026-12-18T10:02:40Z", "correlationId": "a41f..." }
]
```

HU-03 pertenece al cliente final, pero el MVP no tiene autoservicio para él. En la v1, este historial lo consultan el comercial y los demás roles internos. El acceso del cliente final queda fuera (apartado 14).

### **7.7 Confirmar o rechazar la reserva (HU-02)**

**`POST /pedidos/{id}/confirmar-reserva`** (sin cuerpo)

| Situación | Respuesta |
| :---- | :---- |
| Pedido en `PENDIENTE_RESERVA` | `200` con el pedido en `CONFIRMADO` y sus reservas en `CONFIRMADA` |
| Pedido ya `CONFIRMADO` | `200` con el pedido tal como está. No se repite nada (apartado 9.2) |
| Pedido `RECHAZADO` | `409 TRANSICION_NO_PERMITIDA`, con `estadoActual` |
| Otra persona cambió el pedido en el mismo instante | El servidor relee el estado y responde según las filas anteriores. El cliente nunca ve el conflicto interno |
| Rol distinto de ALMACEN | `403 ACCESO_DENEGADO` |

**`POST /pedidos/{id}/rechazar-reserva`**

```json
{ "motivo": "Mercancía dañada en almacén" }
```

`motivo` es obligatorio, de 5 a 200 caracteres. Es un texto de trabajo: la interfaz avisa de que no se escriban datos personales. Las respuestas siguen la misma tabla que confirmar: `200` si ya estaba `RECHAZADO` (se conserva el motivo original y se ignora el nuevo), `409` si está en otro estado final.

La interfaz del almacén pide confirmación antes de enviar las dos acciones (diálogo de confirmación del plan de trabajo) y explica la consecuencia: al rechazar se libera el stock y el comercial ve el pedido como rechazado.

### **7.8 Operación**

**`GET /salud`** responde `200 {"estado": "OK", "version": "1.0.0"}` si el servicio y la base de datos responden, y `503` si no. No devuelve detalles internos. La usa el paso 6 del despliegue de la UT3 (apartado 9.3, «Activar y verificar»).

**`GET /operacion/metricas`** (rol OPERACION, paso 7 de la demo):

```json
{
  "generadoEn": "2026-12-18T10:30:00Z",
  "contandoDesde": "2026-12-18T08:00:00Z",
  "pedidosPorEstado": { "PENDIENTE_RESERVA": 4, "CONFIRMADO": 12, "RECHAZADO": 1 },
  "pedidosDuplicados": 0,
  "reenviosAbsorbidos": 3,
  "pedidosPendientesMasDe30Min": 0,
  "erroresSincronizacionUltimaHora": 1,
  "errores5xxUltimaHora": 0,
  "latenciaP95CrearPedidoMs": 420,
  "latenciaP95ConsultarPedidoMs": 95
}
```

`pedidosDuplicados` corresponde a K2 y debe ser 0\. Si pasa de 0, el mecanismo de idempotencia ha fallado. `reenviosAbsorbidos` cuenta las veces que llegó un `idOrigen` repetido y no se creó un pedido nuevo: es la prueba de que el control funciona. `pedidosPendientesMasDe30Min` es el criterio de salud S-33 de la UT3. `erroresSincronizacionUltimaHora` cuenta las respuestas `409`, `422` y `5xx` a `POST /pedidos` y alimenta el KPI «Errores de sincronización» de la Guía práctica UT4 (apartado 16). `errores5xxUltimaHora` cuenta los de cualquier operación, salvo `GET /salud`.

* **Desde cuándo cuentan:** `reenviosAbsorbidos` cuenta desde `contandoDesde`, el último arranque del servicio. Los errores y las latencias son de la última hora y también empiezan de cero al arrancar (ADR-008).  
* **Latencias:** son el percentil 95 de las respuestas correctas, medido en el servidor. Valen `null` si no ha habido ninguna en la última hora.  
* **Objetivos:** `latenciaP95ConsultarPedidoMs` se compara con REQ-08 (menos de 3 s). Crear un pedido no tiene objetivo en los requisitos. REQ-01 (ficha de cliente, menos de 2 s) no sale en estas métricas: se comprueba en las pruebas de rendimiento.

## **8\. Catálogo de errores**

Todos los errores llevan `type`, `title`, `status`, `detail`, `instance`, `codigo` y `correlationId`. El `detail` está escrito para la persona usuaria: dice qué ha pasado y qué puede hacer. Nunca incluye trazas, consultas SQL ni datos de otros usuarios.

| HTTP | `codigo` | Cuándo | Acción que se propone a la persona usuaria | ¿La PWA reintenta? |
| :---- | :---- | :---- | :---- | :---- |
| 400 | `DATOS_NO_VALIDOS` | Falta un campo o tiene un formato incorrecto. Lleva `errores[]` con `campo` y `mensaje`, salvo si el cuerpo no se puede leer (JSON mal escrito) | Corregir los campos marcados | No |
| 400 | `PARAMETRO_NO_VALIDO` | Filtro o paginación incorrectos | Cambiar la búsqueda | No |
| 401 | `NO_AUTENTICADO` | Sin token o token caducado | Volver a entrar | Sí, después de entrar |
| 401 | `CREDENCIALES_INCORRECTAS` | Usuario o contraseña incorrectos | Revisar los datos de acceso | No |
| 403 | `ACCESO_DENEGADO` | El rol no permite la operación | Ninguna. Contactar con administración si es un error | No |
| 404 | `CLIENTE_NO_ENCONTRADO`, `PRODUCTO_NO_ENCONTRADO`, `PEDIDO_NO_ENCONTRADO` | No existe o no es visible para ese usuario | Revisar el código | No |
| 404 | `RECURSO_NO_ENCONTRADO` | La ruta no existe en la API | Ninguna: es un fallo de la PWA | No |
| 405 | `METODO_NO_PERMITIDO` | La ruta existe, pero no admite ese método HTTP | Ninguna: es un fallo de la PWA | No |
| 409 | `ID_ORIGEN_REUTILIZADO` | El `idOrigen` ya se usó para otro pedido | Ninguna: es un fallo de la PWA. Se registra como incidencia | No |
| 409 | `STOCK_INSUFICIENTE` | Alguna línea pide más de lo disponible. Lleva `lineas[]` | Reducir cantidades o quitar líneas y enviar un pedido nuevo | No |
| 409 | `TRANSICION_NO_PERMITIDA` | La acción no es posible en el estado actual. Lleva `estadoActual` | Actualizar la pantalla para ver el estado real | No |
| 422 | `CLIENTE_NO_VALIDO`, `PRODUCTO_NO_VALIDO` | El cliente o un producto está inactivo | Elegir otro cliente o producto | No |
| 429 | `DEMASIADAS_PETICIONES` | Se superó un límite (apartado 4.4) | Esperar el tiempo indicado | Sí, tras `Retry-After` |
| 503 | `SERVICIO_NO_DISPONIBLE` | La base de datos o un bloqueo no respondió a tiempo | El pedido se enviará de nuevo automáticamente | Sí, con el mismo `idOrigen` |
| 500 | `ERROR_INTERNO` | Fallo no previsto | Volver a intentarlo más tarde | Sí, con el mismo `idOrigen` |

## **9\. Idempotencia, concurrencia y reintentos**

### **9.1 Creación (R4-01, REQ-03)**

* La PWA genera el `idOrigen` **una sola vez**, cuando el comercial pulsa «Guardar», y lo guarda junto al pedido en el dispositivo. Todos los reenvíos usan el mismo.  
* La base de datos tiene una restricción de unicidad sobre `idOrigen`. Aunque dos peticiones iguales lleguen a la vez, solo una puede insertarse. La otra recibe el pedido ya creado.  
* Un reenvío con el mismo `idOrigen` devuelve `200` y el pedido tal como está ahora (si el almacén ya lo confirmó, sale `CONFIRMADO`). No devuelve `201` otra vez, para que la PWA y las métricas distingan un pedido nuevo de un reenvío.  
* «Mismo contenido» (7.5, reglas 4 y 5) es el mismo `clienteId` y los mismos productos con las mismas cantidades. No cuentan el orden de las líneas ni `fechaCreacionCliente`, que es informativa: rechazar un reenvío por eso dejaría en `CONFLICTO` un pedido que ya está registrado, y R4-01 pide devolver su estado. El pedido guardado no cambia.  
* La retención de stock va en la misma transacción que la inserción. Dos pedidos simultáneos sobre el mismo producto no pueden dejar `disponible` por debajo de 0: la actualización del stock comprueba la cantidad en la propia sentencia o bloquea la fila del producto mientras dura la transacción.

### **9.2 Transiciones (evitar la doble confirmación)**

* La idempotencia es por estado: si el pedido ya está en el estado de destino, se responde `200` sin repetir el efecto.  
* Cada pedido tiene un campo `version`. La actualización solo se aplica si la versión no ha cambiado desde que se leyó (bloqueo optimista). Si dos personas de almacén confirman a la vez, una gana. La otra relee el estado, ve `CONFIRMADO` y recibe `200`. Si una confirmaba y la otra rechazaba, la segunda recibe `409 TRANSICION_NO_PERMITIDA` con el estado real.  
* Las reservas se crean con el pedido y una transición solo cambia su estado. No hay ninguna operación que cree reservas nuevas sobre un pedido existente, así que no se puede reservar dos veces la misma línea.

### **9.3 Reintentos de la PWA**

| Parámetro | Valor (supuesto S-38) |
| :---- | :---- |
| Tiempo máximo de espera por petición | 10 s |
| Reintentos automáticos | 3, a los 2, 4 y 8 s |
| Qué se reintenta | Sin red, timeout, `429`, `500` y `503`. Nunca `400`, `403`, `404`, `409` ni `422` |
| Espera máxima en el servidor | 3 s para conectar con la base de datos y 3 s para una fila bloqueada. Después responde `503` con `Retry-After: 2`. Es menos que los 10 s de la PWA, para que reciba la respuesta y no un timeout |
| Tras agotar los reintentos | El pedido queda en sincronización `PENDIENTE` y se vuelve a intentar al recuperar la conexión, al volver a la app o al entrar. También se puede pulsar «Enviar ahora» |

Mientras no se sepa si un pedido enviado llegó, la PWA no deja modificarlo: con otro contenido ya no sería un reenvío (9.1). Solo se puede reenviar igual, con el mismo `idOrigen` y el mismo `X-Correlation-Id`, o descartarlo.

### **9.4 Aplicación a la incidencia DEF-DAM-01**

DEF-DAM-01 (Documentación del cliente UT5, apartado 4): la interfaz muestra `PED-0180` como confirmado, la base de datos lo tiene como pendiente y el log registra un timeout de 3 s tras un reintento.

| Pregunta del cliente | Respuesta con este contrato |
| :---- | :---- |
| ¿Detener o continuar? | Se detiene la acción sobre ese pedido hasta comprobar su estado. El resto del servicio sigue |
| ¿Cuál es el estado autorizado? | El que devuelve `GET /pedidos/PED-0180`, que lee la base de datos (D-10). La interfaz no puede mostrar «confirmada» sin haber recibido un `200` de `confirmar-reserva`. Que lo hiciera es el defecto que hay que corregir en la PWA |
| ¿Cómo se evita la doble reserva? | Repetir `confirmar-reserva` es seguro: si la primera llegó, la segunda devuelve `200` sin efecto. Si no llegó, la segunda confirma. Las reservas ya existen y solo cambian de estado (apartado 9.2) |
| ¿Cómo se comunica y se registra? | La pantalla muestra «Comprobando el estado del pedido» y, después, el estado real. El `correlationId` enlaza la petición que dio timeout con su línea de log y, si se aplicó, con su entrada en el historial |
| ¿Recuperación o rollback? | Recuperación hacia delante: consultar el estado y, si sigue en `PENDIENTE_RESERVA`, repetir la confirmación. No hace falta restaurar datos porque la transacción es atómica: o se guardó todo o nada |

## **10\. Observabilidad**

Cada petición que cambia datos escribe una línea de log estructurada (JSON) con estos campos. Amplían los de R4-06 de la UT3:

| Campo | Ejemplo | Para qué |
| :---- | :---- | :---- |
| `fecha` | `2026-12-18T09:15:01Z` | Orden de los hechos |
| `nivel` | `INFO`, `WARN`, `ERROR` | Filtrar |
| `evento` | `PEDIDO_CREADO` | Contar y buscar |
| `correlationId` | UUID | Seguir una operación de principio a fin (R4-02) |
| `pedidoId`, `idOrigen` | `PED-0181` | Seguir un pedido (R4-02) |
| `estadoAnterior`, `estadoNuevo` |  | Reconstruir las transiciones |
| `usuarioId`, `rol` | `USR-003`, `COMERCIAL` | Quién lo hizo, sin nombre |
| `intento` | `2` | Reintentos (R4-06), desde `X-Intento` |
| `versionCliente`, `versionServidor` | `1.0.0` | Qué artefacto falló (R3-04) |
| `bytesRespuesta` | `812` | Transferencia por pedido (K1) |
| `duracionMs` | `140` | Latencia |
| `resultado` | `OK`, `codigo` del error | Errores por tipo |

Nunca se registran nombres, teléfonos, correos, contraseñas, tokens ni el cuerpo completo de la petición (R4-06, QA-05).

Hay una sola línea por petición, escrita al terminar. También la escriben las consultas que tienen un evento, como un acceso denegado. Un campo que no se conoce no aparece. Además salen `mensaje` (la operación y el estado HTTP), `logger_name` y `thread_name`.

| Evento | Nivel |
| :---- | :---- |
| `PETICION` (cambia datos o abre una sesión y no tiene un evento propio) | INFO |
| `PEDIDO_CREADO`, `RESERVA_CONFIRMADA`, `RESERVA_RECHAZADA` | INFO |
| `REENVIO_ABSORBIDO` (llegó un `idOrigen` repetido) | INFO |
| `STOCK_INSUFICIENTE`, `TRANSICION_NO_PERMITIDA` | WARN |
| `ACCESO_DENEGADO`, `LOGIN_FALLIDO`, `LIMITE_SUPERADO` | WARN |
| `ID_ORIGEN_REUTILIZADO`, `ERROR_INTERNO`, `SERVICIO_NO_DISPONIBLE` | ERROR |

La retención de los logs sigue la política que se apruebe (R3-09). Mientras tanto, en los entornos del proyecto todos los datos son ficticios.

## **11\. Versionado y compatibilidad**

| Tipo de cambio | Ejemplos | Versión |
| :---- | :---- | :---- |
| Compatible | Añadir un campo opcional en una respuesta, una operación nueva o un filtro opcional | Sigue en v1. Se anota en el registro de cambios del contrato |
| Incompatible | Quitar o renombrar un campo, cambiar su tipo o su significado, añadir un campo obligatorio en una petición, añadir un estado nuevo al pedido | Pasa a v2 |

* Un cambio incompatible convive con la versión anterior durante un periodo anunciado antes de retirarla (Material teórico UT4, apartado 17). Durante el proyecto no se prevé ninguno.  
* Añadir un estado se trata como incompatible porque la PWA decide qué mostrar según el estado.  
* Todo cambio del contrato entra por pull request y actualiza este documento en el mismo cambio. Si no, la automatización AU-05 de la UT3 bloquea el cierre.

## **12\. Pruebas de contrato mínimas**

Previenen QA-01 (contrato API incompatible). Se ejecutan en el pipeline (fase de pruebas, UT3, apartado 8).

| ID | Caso | Resultado esperado |
| :---- | :---- | :---- |
| PC-01 | Crear pedido válido | `201`, `PENDIENTE_RESERVA`, una reserva `PENDIENTE` por línea, `disponible` reducido |
| PC-02 | Reenviar el mismo `idOrigen` | `200`, mismo `id`, sin pedido nuevo, `reenviosAbsorbidos` \+ 1 |
| PC-03 | Dos envíos simultáneos del mismo `idOrigen` | Un solo pedido en la base de datos |
| PC-04 | Línea con más cantidad que la disponible | `409 STOCK_INSUFICIENTE`, nada guardado |
| PC-05 | Confirmar un pedido pendiente | `200`, `CONFIRMADO`, historial con una entrada nueva |
| PC-06 | Confirmar dos veces | Segunda respuesta `200`, sin entrada nueva en el historial |
| PC-07 | Confirmar y rechazar a la vez | Uno `200` y el otro `409 TRANSICION_NO_PERMITIDA` |
| PC-08 | Rechazar sin motivo | `400 DATOS_NO_VALIDOS` |
| PC-09 | Rechazar | `200`, `RECHAZADO`, stock liberado |
| PC-10 | Comercial confirma una reserva | `403 ACCESO_DENEGADO` |
| PC-11 | Comercial pide el pedido de otro | `404 PEDIDO_NO_ENCONTRADO` |
| PC-12 | Petición sin token | `401 NO_AUTENTICADO` |
| PC-13 | Error de cualquier tipo | Cuerpo con `codigo` y `correlationId`, y la misma `X-Correlation-Id` en la cabecera |
| PC-14 | Revisión de una muestra de logs tras PC-01 a PC-13 | Ningún dato personal ni token |

## **13\. Trazabilidad**

| Origen | Cómo lo cubre el contrato |
| :---- | :---- |
| HU-01, REQ-02 | `POST /pedidos` con validación de disponibilidad (7.5) |
| HU-02 | `confirmar-reserva` y `rechazar-reserva` (7.7) |
| HU-03 | `GET /pedidos/{id}` y `/historial`, solo para roles internos (7.6) |
| REQ-01 | `GET /clientes` y `/clientes/{id}`, menos de 2 s (7.3) |
| REQ-03, R4-01, INC-01, QA-03 | Idempotencia por `idOrigen` (9.1) |
| REQ-04, R4-07 | Estado de sincronización en la PWA (6.3) |
| HU-06, REQ-02, UT1 apartado 8.1 (pérdida de conexión durante el registro) | Cola en IndexedDB con reenvío idempotente (6.3 y 9.1) |
| R4-04 | Estados de sincronización (6.3) y estados del pedido (6.1), separados (D-02) |
| REQ-06, INC-04 | Cuentas nominativas y roles (4) |
| REQ-08 | `GET /pedidos/{id}`, menos de 3 s (7.6) |
| R4-02, R4-06, QA-05 | Identificador de correlación y campos de log (10) |
| QA-01 | Contrato versionado y pruebas de contrato (11 y 12\) |
| DEF-DAM-01 | Estado autorizado, idempotencia y correlación (9.4) |
| Demo UT5, pasos 1 a 8 | Login (1), crear pedido (2), productos (3), confirmar (4), historial (5), `STOCK_INSUFICIENTE` o `403` (6), métricas (7) y rollback del despliegue de la UT3 (8) |

## **14\. Fuera de alcance de la v1**

* Alta y modificación de clientes y productos: se cargan con el script de datos sintéticos.  
* Confirmación parcial de un pedido (D-03).  
* Preparación, envío y facturación (fuera del MVP desde la UT1).  
* Incidencias y soporte (HU-04), indicadores de Dirección (HU-05) y autoservicio del cliente final (HU-03 para el cliente).  
* Notificaciones de cambio de estado.  
* Cancelación de pedidos y anulación de una confirmación.  
* Trabajo sin conexión durante una jornada completa, con el catálogo completo en el dispositivo (apartado 6.3).  
* Integración con StockControl y la importación desde las aplicaciones heredadas (apartado 15, D-11).  
* Exportación de datos para la prueba de salida.  
* Refresco de token.

## **15\. Supuestos y decisiones del equipo**

### **Supuestos**

La numeración continúa la de la UT3 (S-33).

| ID | Supuesto | Cómo validarlo |
| :---- | :---- | :---- |
| S-34 | El token dura 30 minutos | Ajustarlo con la política de seguridad cuando Dirección la apruebe |
| S-35 | Límites de 5 accesos fallidos en 15 minutos y 120 peticiones por minuto | Medir el uso real en el piloto |
| S-36 | Producto tiene `stockFisico`. El cliente no da campo de stock (Documentación del cliente UT4, apartado 7\) | Confirmar con Dirección el campo y su origen en StockControl antes de ampliar el piloto (D-11) |
| S-37 | Un pedido tiene como máximo 50 líneas | Comprobarlo con los 180 pedidos y 240 líneas de los datos ficticios |
| S-38 | Timeout de 10 s y 3 reintentos a los 2, 4 y 8 s | Ajustarlos con la latencia medida en el piloto |
| S-39 | La carga de referencia para los objetivos de respuesta son 12 usuarios simultáneos, el número de usuarios ficticios del prototipo (Documentación del cliente UT4, apartado 7\) | La Documentación del cliente pide carga y percentil, pero no da cifras. Sustituirla por la carga real del piloto |

### **Decisiones del equipo que afectan al contrato (15/12/2026)**

| ID | Decisión | Efecto en el contrato |
| :---- | :---- | :---- |
| D-11 | En el MVP y el piloto, el stock de los productos del piloto vive en la nueva plataforma, cargado con el script de datos sintéticos como si fuera una importación desde StockControl. StockControl no se retira ni se modifica: sigue siendo la fuente del resto del catálogo y de la preparación. El adaptador con StockControl entra en el roadmap como condición para ampliar el piloto | El servidor es la fuente autorizada del stock que valida `POST /pedidos` (D-10). Se declara como reserva ante Dirección en la UT5. Respeta la decisión de la UT2 de encapsular StockControl antes que sustituirlo |
| D-12 | HU-06 entra acotada a la pérdida de conexión durante el registro, con un interruptor de configuración | Apartado 6.3. La API no cambia: el mismo `POST /pedidos` idempotente sirve con y sin conexión |
| D-13 | No hay cancelación en la v1 | Se quitan la operación `cancelar` y los estados `CANCELADO` y `ANULADA`. El paso 8 de la demo se cubre con el rollback del despliegue |
| D-14 | Se anotan en el registro de coherencia de la memoria (apartado 3\) cuatro cambios: R4-04 pasa a dos estados separados (D-02); REQ-09 pasa de SQLite a IndexedDB; REQ-05 deja de enviar el pedido a StockControl y lo pone en la bandeja del almacén de la nueva plataforma (D-11); HU-06 entra acotada (D-12) | Ninguno. Es trazabilidad para la memoria |

## **16\. Registro de cambios**

Cambios compatibles de la v1 (apartado 11). Ninguno obliga a cambiar la PWA.

| Versión | Fecha | Cambio | Apartado |
| :---- | :---- | :---- | :---- |
| 1.0 | 15/12/2026 | Versión inicial | Todos |
| 1.1 | 17/12/2026 | `X-Correlation-Id`: el servidor genera uno nuevo también si el recibido no es un UUID válido | 3 |
| 1.1 | 17/12/2026 | `X-Version-Cliente`: si falta, la petición no se rechaza en la v1; el log registra `desconocida` | 3 |
| 1.1 | 17/12/2026 | Nuevos códigos `RECURSO_NO_ENCONTRADO` (404) y `METODO_NO_PERMITIDO` (405), para que todo error lleve `codigo` (PC-13) | 8 |
| 1.1 | 17/12/2026 | `DATOS_NO_VALIDOS`: sin `errores[]` cuando el cuerpo no se puede leer, porque no se sabe qué campo falla | 8 |
| 1.2 | 19/12/2026 | Login: `400` si faltan datos, longitud máxima de los campos y misma respuesta para una cuenta inactiva | 7 |
| 1.2 | 19/12/2026 | Límite de accesos: cuenta también para usuarios que no existen y se pone a cero con un acceso correcto | 4.4 |
| 1.3 | 19/12/2026 | Búsqueda de clientes: orden por nombre y código, y los espacios de los extremos no cuentan para el mínimo de 2 caracteres | 7.3 |
| 1.4 | 20/12/2026 | Consulta de productos: `q` o `ids` (no los dos), hasta 100 códigos, orden, y qué pasa con los productos inactivos o que no existen | 7.4 |
| 1.5 | 20/12/2026 | Crear pedido: qué es «mismo contenido» en un reenvío (cliente, productos y cantidades) | 9.1 |
| 1.5 | 20/12/2026 | Crear pedido: `fechaCreacionCliente` es opcional, y una `cantidad` con decimales se rechaza en lugar de recortarse | 7.5 |
| 1.5 | 23/12/2026 | `503`: cuánto espera el servidor antes de responderlo y valor de `Retry-After` | 9.3 |
| 1.6 | 28/12/2026 | Lista de pedidos: orden general, extremos del rango de fechas, combinación de filtros, cliente inexistente y nombre del campo `numeroLineas` | 7.6 |
| 1.6 | 28/12/2026 | Consulta con varios roles: manda el más amplio | 7.6 |
| 1.7 | 30/12/2026 | Métricas: campo nuevo `contandoDesde`, latencias `null` si no hay datos y qué cuenta cada una | 7.8 |
| 1.7 | 30/12/2026 | Corrección: las latencias se comparaban con REQ-01, que es de la ficha de cliente y no se mide aquí | 7.8 |
| 1.7 | 30/12/2026 | Logs: una línea por petición, evento `PETICION` y campos añadidos | 10 |
| 1.7 | 30/12/2026 | PWA: un pedido enviado y sin respuesta definitiva no se puede modificar, solo reenviar o descartar | 9.3 |
| 1.8 | 30/12/2026 | PWA: el `idOrigen` se guarda antes de enviar; qué pasa con el interruptor apagado; cola por usuario; `400`, `403` y `404` cuentan como `CONFLICTO` | 6.3 |
