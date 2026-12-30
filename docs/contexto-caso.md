# SoftWorld Solutions · Contexto del caso

## Contexto
Proyecto académico (DAM, Linkia FP) sobre un caso ficticio: SoftWorld Solutions S.L. tiene
5 apps aisladas (ClientDesk, SalesGo, StockControl, SupportPortal, ReportsLite), sin
identificador único de cliente y conectadas con CSV y copias manuales.
Equipo de 3: David (desarrollo y operación), Fernando (desarrollo, UX y calidad), Pau (producto, viabilidad y defensa).
Este repo es el **vertical slice** de UT4, que se demuestra en UT5 ante un comité ficticio.
No inventes cifras ni datos del caso.

## Documentos de referencia (léelos antes de programar)
- **`docs/api/contrato-api.md`**: contrato de la API v1. Es la fuente de verdad técnica: endpoints, estados,
  errores, idempotencia, concurrencia, seguridad, logs y pruebas de contrato (PC-01 a PC-14).
  Cuando el backend publique `docs/api/openapi.yaml` con springdoc, ese fichero pasa a ser la referencia.
- **`docs/plan-trabajo-ut4-ut5.md`**: qué se entrega, calendario, alcance y reparto de tareas.
- **`docs/adr/`**: decisiones de arquitectura.
Si este resumen contradice al contrato, manda el contrato. Señala la contradicción.

## Problema y alcance (decidido en UT1, cerrado el 15/12)
- Flujo: el comercial busca un cliente → crea un pedido validando la disponibilidad (se retiene el stock) →
  el pedido llega UNA sola vez → el almacén confirma o rechaza la reserva → el comercial ve el estado y el historial.
- Excepción obligatoria: pérdida de conexión durante el registro (INC-01: pedido duplicado al reconectar).
- **Vertical slice (código real):** acceso nominativo con roles, búsqueda y ficha de cliente, HU-01 (crear pedido con
  idempotencia), estado y seguimiento para el comercial, HU-02 (bandeja del almacén), HU-06 acotada, salud y métricas.
- **Solo prototipo navegable:** HU-03 cliente final, HU-04 soporte, HU-05 Dirección.
- **Fuera:** cancelación, confirmación parcial, preparación, envío, facturación, notificaciones, IA, integración con StockControl.

## Estados: son DOS y están separados (contrato D-02)
- **Estado del pedido** (servidor, en la base de datos): `PENDIENTE_RESERVA` → `CONFIRMADO` | `RECHAZADO` (finales).
- **Estado de la reserva** (servidor, una por línea): `PENDIENTE` → `CONFIRMADA` | `RECHAZADA`. Cambia siempre con su pedido.
- **Estado de sincronización** (**solo en la PWA**, nunca en la API ni en la base de datos): `PENDIENTE`, `COMPLETADO`, `CONFLICTO`.
  R4-04 de UT3 se reinterpreta así (cambio anotado en el registro de coherencia).

## Reglas críticas (detalle en el contrato)
- Idempotencia de creación por `idOrigen` (UUID generado por la PWA), con restricción UNIQUE en la base de datos.
  Reenvío con el mismo idOrigen → 200 con el pedido existente, nunca un pedido nuevo (R4-01, REQ-03).
  Es reenvío si coinciden usuario, cliente, productos y cantidades (contrato §9.1); si no, 409 `ID_ORIGEN_REUTILIZADO`.
- En la PWA, `BorradorPedido` guarda el pedido en curso y su envío. Si no se sabe si llegó, solo se puede reenviar igual o descartar
  (contrato §9.3). Se guarda en IndexedDB con su `idOrigen` antes de enviarlo (REQ-09).
- `ColaPedidos` (HU-06) reenvía a los 2, 4 y 8 s, al volver la conexión y al entrar. Se apaga con `colaSinConexion` en
  `frontend/public/config.json` (R4-11); entonces el reenvío es manual. Detalle en el contrato §6.3 y en ADR-002.
- Al consultar un pedido, la PWA solo enseña el estado que acaba de responder el servidor: si falla, no deja el anterior
  (DEF-DAM-01). Administración y soporte ven los productos por su código, porque no pueden consultar productos (contrato §4.3).
- El stock se retiene al crear el pedido, en la misma transacción (D-04). `disponible = stockFisico - stockRetenido`.
- Las transiciones son acciones explícitas (`confirmar-reserva`, `rechazar-reserva`), idempotentes por estado y con
  bloqueo optimista (`version`) (D-06, D-07).
- El servidor es la única fuente autorizada del estado (D-10).
- Errores en formato Problem Details (RFC 9457) con `codigo` y `correlationId` (D-08).
- `X-Correlation-Id` en todas las peticiones y en los logs (D-09, R4-02).
- Logs estructurados sin datos personales ni tokens (R4-06). Hay una línea JSON por petición: los eventos se anotan con
  `RegistroPeticion.anotar(Evento, campos)`, no con `log.info` (ADR-008).

## Otros requisitos que el código debe cumplir (UT3 §13.1)
- R4-03: sin microservicios ni cloud; contenedores solo donde lo justifica un ADR.
- R4-05: migraciones Flyway compatibles hacia atrás (expand → contract en versiones distintas).
- R4-08: flujo usable con teclado, texto al 200 %, contraste suficiente y errores comprensibles. El almacén conserva atajos de teclado.
- R4-09: solo datos sintéticos, generados por un script versionado (60 clientes, 120 productos, 180 pedidos, 240 líneas,
  35 incidencias, 12 usuarios; casos de reconexión, conflicto, pedido repetido y stock insuficiente).
  Hecho en `scripts/datos-sinteticos.sql` (casos en `scripts/README.md`), salvo las incidencias, que van con el prototipo de HU-04.
  La contraseña de las cuentas se elige al cargarlo. Alguien ajeno levanta el entorno siguiendo el README.
- R4-10: configuración fuera del código (`.env.example`), ningún secreto en el repo (incluida la clave de firma del JWT).
- R4-11: artefacto construido una vez con versión semántica. La cola offline se activa con un interruptor en el
  **fichero de configuración de la PWA**, no en el backend.
- REQ-06 (Must): cuentas nominativas con roles; nada de cuentas compartidas.
- REQ-09 (Must): el borrador sobrevive a un cierre inesperado (IndexedDB en la PWA; en UT1 decía SQLite).

## Tecnologías (cerradas el 15/12)
- Backend: Java 21, Spring Boot, Spring Security con JWT, Spring Data JPA, Flyway, springdoc (OpenAPI). PostgreSQL.
- Frontend: Angular, `@angular/pwa`, IndexedDB.
- Pruebas: JUnit, Testcontainers (backend); Playwright y axe-core (extremo a extremo y accesibilidad).
- Entorno: Docker Compose. Repositorio y pipeline: GitHub y GitHub Actions. Sin servicios cloud.

## Decisiones (ver `docs/adr/`)
- ADR-001: monolito modular con 5 módulos: `acceso`, `clientes`, `catalogo`, `pedidos` (pedidos y reservas), `operacion`,
  más `compartido` (técnico). Un módulo solo usa los servicios de otro, nunca sus tablas ni su repositorio.
- ADR-002: cliente PWA (Angular) con IndexedDB. HU-06 acotada: cola offline con reenvío por el mismo idOrigen.
- ADR-003: Docker Compose (Postgres para desarrollo; entorno completo para demo y producción simulada).
- ADR-004: tests de integración con Testcontainers (PostgreSQL real), no H2.
- ADR-005: modelo físico de datos. `id` interno + `codigo` legible (`PED-0180`); `stock_retenido` como columna de `producto`;
  **Incidencia sin tabla en la v1** (solo en el modelo de la memoria y en los datos del prototipo de HU-04);
  `usuario.activo` como vigencia (supuesto S-40). Un trigger impide crear un pedido que no esté en `PENDIENTE_RESERVA` y
  cambiar un estado final; historial, reservas, stock y `version` los cuadra el servicio (pruebas de HU-01 hechas; las de HU-02, pendientes en el ADR).
- ADR-006: acceso con JWT firmado con HS256 (clave en `JWT_CLAVE`), contraseñas con BCrypt y límite de accesos fallidos en
  memoria. Todo exige token salvo `POST /auth/login` y `GET /salud`; el rol se declara en cada operación con `@PreAuthorize`.
  Riesgo aceptado: un usuario desactivado conserva su token hasta que caduca (30 minutos como máximo).
- ADR-007: la PWA y la API comparten origen (`/api/v1`; en desarrollo, proxy de `ng serve`). El token vive en memoria: al recargar
  se vuelve a entrar. Pantallas y roles, en `frontend/src/app/nucleo/secciones.ts`; las peticiones pasan por un interceptor.
- ADR-008: métricas en memoria (empiezan de cero al arrancar) y recuentos en la base de datos; una línea de log JSON por
  petición, escrita por `FiltroRegistro`. `GET /salud` y `GET /operacion/metricas` hechos, con su pantalla.
- ADR-009: diseño propio en un solo archivo, `frontend/src/sistema-diseno.scss`, sin librería de componentes. Los colores salen del
  logo de Solutions Software S.A., la empresa del equipo, que desarrolla la aplicación para SoftWorld. La letra (Figtree) y los
  dibujos (propios, en `frontend/public/ilustraciones/`) van con la aplicación y se ven sin conexión. En el móvil, el menú va abajo.
- Ramas: `main` + ramas cortas; versiones con etiquetas en `main` (ver `CONTRIBUTING.md`).