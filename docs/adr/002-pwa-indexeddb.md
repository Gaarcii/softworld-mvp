# ADR-002: Cliente PWA (Angular) con IndexedDB para persistencia local

- Estado: Aceptada
- Fecha: 2026-12-17
- Requisitos relacionados: REQ-02, REQ-04, REQ-09, R4-07, R4-08

## Contexto
El comercial registra pedidos en movilidad y puede perder la conexión (INC-01). En UT1, REQ-09 indicaba recuperar
el borrador "desde la base de datos local SQLite", que es lo propio de una app nativa. El almacén trabaja en puesto fijo.

## Alternativas
- **PWA (Angular)**: un único código para móvil y escritorio, instalable, con service worker.
- **App híbrida (Capacitor + SQLite)**: mantiene SQLite, pero añade empaquetado nativo y distribución.
- **App nativa**: dos bases de código; fuera del alcance de un MVP de 3 personas.

## Decisión
**PWA con Angular.** La persistencia local usa **IndexedDB**, la base de datos del navegador, en lugar de SQLite.
- El service worker cachea la aplicación para que abra sin conexión.
- IndexedDB guarda el borrador del pedido y la cola de pedidos pendientes de sincronizar.
- El reenvío se lanza al recuperar la conexión (evento `online`) y al abrir la app.
  No usamos Background Sync como mecanismo principal porque solo está disponible en navegadores basados en Chromium.

## Cambio respecto a UT1
REQ-09 pasa de "SQLite local" a "persistencia local (IndexedDB)". El objetivo del requisito (no perder el borrador
ante un cierre inesperado) se mantiene. Se anota en el registro de coherencia de UT4.

## Consecuencias
- (+) Un solo cliente para comercial y almacén, accesible en móvil y en el puesto Windows (resuelve que la reserva
  "solo pueda hacerse desde el puesto Windows").
- (+) Accesibilidad con estándares web (R4-08).
- (−) IndexedDB tiene límites de almacenamiento que dependen del navegador. Aceptable: solo guarda borradores y la cola.
- (−) El service worker no funciona con `ng serve`: las pruebas offline exigen un build de producción servido como estático.
- Orden de implementación: primero el `POST /pedidos` idempotente (servidor) y después la cola offline (cliente).

## Cómo queda implementado (30/12/2026)
- Una base de datos `softworld` con tres almacenes: `borradores` (uno por usuario), `cola` (por `idOrigen`) y `ajustes`
  (la última configuración leída). Sin librerías: `frontend/src/app/nucleo/almacen.ts`.
- El paso del borrador a la cola va en una sola transacción: el pedido nunca queda en los dos sitios ni en ninguno.
- Se guarda el nombre del cliente, pero nunca su contacto ni el token. Un pedido enviado se borra del dispositivo.
- El interruptor de la cola es `colaSinConexion`, en `frontend/public/config.json`. El service worker no lo guarda, para
  poder cambiarlo en el servidor sin generar otra versión (R4-11). Sin red vale el último valor leído.
- Lo consultado para pedir sin red (contrato §6.3) vive en memoria: tras recargar sin conexión no se puede entrar (ADR-007).
