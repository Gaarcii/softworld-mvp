# SoftWorld Solutions · Contexto del caso

## Contexto
Proyecto académico (DAM, Linkia FP) sobre un caso ficticio: SoftWorld Solutions S.L. tiene
5 apps aisladas (ClientDesk, SalesGo, StockControl, SupportPortal, ReportsLite), sin
identificador único de cliente y conectadas con CSV y copias manuales.
Equipo de 3. Este repo es el **vertical slice** de UT4, que se demuestra en UT5 ante un comité ficticio.
Fuente de verdad del caso: los informes UT1-UT3 del equipo y la documentación del cliente de UT4.
No inventes cifras ni datos del caso.

## Problema y alcance del MVP (decidido en UT1)
- Flujo: el comercial consulta un cliente existente → registra el pedido desde el móvil →
  el pedido llega UNA sola vez → el almacén reserva stock → el comercial ve el estado.
- Excepción obligatoria: pérdida de conexión durante el registro (INC-01: pedido duplicado al reconectar).
- Fuera de alcance (REQ-10, Won't): alta de cliente, SupportPortal, ReportsLite, IA, informes.
- Funcionalidad piloto (UT3): **M1 = sincronización incremental** con estado visible y sin duplicados.

## Requisitos que el código DEBE cumplir (UT3 §13.1 → UT4)
- R4-01: el servidor no inserta un pedido cuyo identificador de origen ya existe; devuelve el estado del registrado (idempotencia).
- R4-02: el mismo ID de pedido (correlación) en cliente, servidor y almacén; trazable solo con logs.
- R4-03: sin microservicios, cloud ni contenedores salvo que lo justifique un ADR en `docs/adr/`.
- R4-04: estados de sincronización del pedido: PENDIENTE, COMPLETADO, CONFLICTO, más el identificador de origen. Contrato de API versionado.
- R4-05: migraciones compatibles hacia atrás (expand → contract en versiones distintas).
- R4-06: logs de sync con id pedido, versión, estado, reintentos, conflicto, bytes y hora. SIN datos personales.
- R4-07: la UI muestra el estado de sync y la hora de cada pedido.
- R4-08: flujo usable con teclado, texto al 200 %, contraste suficiente y errores comprensibles.
- R4-09: solo datos sintéticos, generados por un script versionado (reconexión, conflicto, pedido repetido, stock insuficiente).
  Alguien ajeno levanta el entorno siguiendo el README.
- R4-10: configuración fuera del código (plantilla `.env.example`) y ningún secreto en el repo.
- R4-11: artefacto construido una vez con versión semántica; la sync se activa con una feature flag.
- REQ-06 (Must): autenticación individual con roles; nada de cuentas compartidas.
- REQ-09 (Must): el borrador del pedido sobrevive a un cierre inesperado (persistencia local con IndexedDB en la PWA; en UT1 decía SQLite, ver ADR-002).

## Modelo de datos (documentación del cliente UT4 §7, campos mínimos)
- Cliente: id común, nombre, contacto, estado (un solo identificador autorizado)
- Producto: id, descripción, unidad, estado (código único)
- Pedido: id, id_origen, cliente, líneas, estado, fechas (transiciones controladas)
- LineaPedido: pedido, producto, cantidad
- Reserva: id, pedido, producto, cantidad, estado (sin doble confirmación)
- Usuario/Rol: id, perfil, permisos, vigencia (mínimo privilegio)
Volumen sintético: 60 clientes, 120 productos, 180 pedidos, 240 líneas, 12 usuarios.

## Escenario de demo UT5 (hay que soportarlo)
DEF-DAM-01: la UI dice "reserva confirmada", pero la BD tiene el pedido pendiente y el servicio
de disponibilidad dio timeout a los 3 s (1 reintento). El sistema debe permitir identificar el
estado autorizado (el persistido), evitar la doble reserva y seguir el caso por el ID de correlación.

## Decisiones tomadas (pendientes de registrar como ADR)
- Monorepo: `backend/` (Spring Boot + Gradle Groovy) y `frontend/` (Angular PWA).
- ADR-002: canal = PWA. Offline con IndexedDB en lugar del SQLite de REQ-09; anotar el cambio en el
  registro de coherencia de UT4. La cola offline va DESPUÉS del `POST /pedidos` idempotente.
- Base de datos: PostgreSQL. Esquema solo con migraciones Flyway.
- Ramas: `main` + ramas cortas por tarea (sin rama `dev`); versiones con etiquetas semánticas en `main`. Ver `CONTRIBUTING.md`.
- Entorno de desarrollo: Docker SOLO para PostgreSQL (un único `docker-compose.yml`, sin compose de prod).
  El backend se arranca desde IntelliJ y el frontend con `ng serve`.
- Configuración: un único `.env` en la raíz, compartido por Docker Compose y Spring (Spring debe importarlo; pendiente en SETUP-02).

## Decisiones tomadas (ver `docs/adr/`)
- ADR-001: monolito modular, paquetes por módulo de negocio (pedidos, reservas, clientes, productos, seguridad, compartido).
  Un módulo solo usa los servicios de otro, nunca su repositorio.
- ADR-002: cliente PWA (Angular) con IndexedDB para borrador y cola offline. La cola va DESPUÉS del POST /pedidos idempotente.
- ADR-003: Docker solo para PostgreSQL; un `.env` en la raíz compartido por Compose y Spring.
- ADR-004: tests de integración con Testcontainers (PostgreSQL real), no H2.
- Ramas: `main` + ramas cortas; versiones con etiquetas en `main` (ver `CONTRIBUTING.md`).

## Convenciones (UT3 §6)
- `main` protegida; ramas cortas: `feat/REQ-03-idempotencia`, `fix/INC-01-...`
- Cada commit referencia su ID: `REQ-03: rechaza pedido con id_origen duplicado`
- Ni binarios ni dependencias locales en el repo. Todo por PR, revisado por alguien que no es el autor.
- Las decisiones van en `docs/adr/NNN-titulo.md` (contexto, alternativas, decisión, consecuencias), nunca en el chat.