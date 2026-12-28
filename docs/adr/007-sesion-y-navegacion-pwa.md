# ADR-007: Sesión, permisos y conexión con la API en la PWA

- Estado: Aceptada
- Fecha: 2026-12-28
- Requisitos relacionados: REQ-06, R4-02, R4-07, R4-08
- Relacionado: `docs/api/contrato-api.md` (§3, §4, §7.2, §8, §9.3), ADR-002, ADR-006

## Contexto
El contrato dice que el token dura 30 minutos, que la PWA lo guarda en memoria y qué cabeceras envía. No dice cómo llega
la PWA a la API, qué pasa al recargar o al caducar la sesión, ni dónde se decide qué pantallas ve cada rol.

## Decisiones

### 1. Mismo origen para la PWA y la API
La PWA llama a la ruta relativa `/api/v1`. En desarrollo, `ng serve` reenvía `/api` al backend (`frontend/proxy.conf.json`).
En la demo tiene que hacerlo el servidor que entregue la PWA (ADR-003, pendiente en la tarea de despliegue).

Alternativa descartada: dos orígenes con CORS. Obliga a mantener una lista de orígenes en el backend y a generar la PWA
con la dirección de cada entorno, en contra de construir el artefacto una sola vez (R4-11).

### 2. Token solo en memoria
Al recargar la página o cerrar la app hay que volver a entrar. Es la consecuencia aceptada de no exponer el token (§4.1).

- El usuario y sus roles se toman de la respuesta del login. La PWA **no llama a `GET /auth/yo` al arrancar**, como dice
  el contrato (§7.2), porque en ese momento nunca tiene token. La operación sigue disponible.
- La PWA no comprueba `caducaEn`: el reloj del dispositivo puede estar mal. La sesión termina cuando el servidor
  responde `401` (D-10). Entonces se vuelve al acceso y, después de entrar, a la página en la que se estaba.

### 3. Una sola lista de secciones
`nucleo/secciones.ts` recoge las pantallas y sus roles según la matriz del contrato (§4.3). De ella salen el menú, los
permisos de las rutas y la página de inicio. Es comodidad, no seguridad: el permiso lo comprueba siempre el servidor.

### 4. Un interceptor para todas las peticiones
Pone el token, `X-Correlation-Id`, `X-Version-Cliente` (la versión de `package.json`) y la espera máxima de 10 s.
Quien reintente una operación pone su propio `X-Correlation-Id`, para que todos los intentos compartan el mismo.

También añade `ngsw-bypass`, para que el service worker no toque la API. Sin red, el worker respondería un `504` propio y
la PWA no distinguiría la falta de conexión de un fallo del servidor, que es lo que necesita la cola (contrato §6.3).

## Consecuencias
- (+) Cada historia añade su pantalla en `app.routes.ts` y no se ocupa de tokens, cabeceras ni caducidad.
- (+) Los errores se enseñan con `aProblema()`, que siempre da un mensaje comprensible.
- (−) Lo que no esté guardado en IndexedDB se pierde al caducar la sesión: el borrador de HU-01 debe guardarse antes (REQ-09).
- (−) Recargar sin conexión abre la app, pero no deja pasar del acceso. La cola se envía después de volver a entrar.
- (−) Fuera de `localhost` hace falta HTTPS: sin él, el navegador no ofrece el service worker ni `crypto.randomUUID`.
