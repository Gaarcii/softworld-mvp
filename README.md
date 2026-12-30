# SoftWorld MVP · Pedido comercial con sincronización

Prototipo (vertical slice) del proyecto intermodular DAM sobre el caso ficticio SoftWorld Solutions S.L.
Flujo: el comercial registra un pedido desde el móvil, el pedido llega una sola vez,
el almacén reserva stock y el comercial ve el estado.

> Proyecto académico. Usa solo datos sintéticos; no representa un entorno de producción.

## Estructura

| Carpeta | Contenido |
|---|---|
| `backend/` | API REST · Spring Boot + Gradle · PostgreSQL · Flyway |
| `frontend/` | PWA · Angular |
| `docs/adr/` | Registro de decisiones de arquitectura |
| `docs/contexto-caso.md` | Contexto del caso y requisitos |
| `scripts/` | Datos sintéticos: carga, usuarios y casos preparados (`scripts/README.md`). Iconos de la PWA a partir del logo (`generar-iconos.py`) |

## Requisitos previos

- Java 21
- Node.js (LTS)
- Docker
- Git

## Puesta en marcha

### 1. Configuración

```bash
cp .env.example .env
```

Edita `.env`:

- `POSTGRES_PASSWORD`: pon tu propia contraseña.
- `JWT_CLAVE`: pon el resultado de `openssl rand -base64 32` (en Windows, desde Git Bash). Sin ella, el backend no arranca.

Si el puerto 5433 está ocupado en tu máquina, cambia `POSTGRES_PORT`.
El `.env` no se sube nunca al repositorio.

### 2. Base de datos (PostgreSQL en Docker)

```bash
docker compose up -d
docker compose ps        # el estado debe ser "healthy"
```

Para pararla: `docker compose down` (los datos se conservan en el volumen).
Para borrar también los datos: `docker compose down -v`.

### 3. Backend

```bash
cd backend
./gradlew bootRun        # en Windows (PowerShell): .\gradlew.bat bootRun
```

También se puede arrancar `BackendApplication` desde IntelliJ.
La API queda en http://localhost:8080. El backend lee el mismo `.env` de la raíz.

Para comprobar que responde: http://localhost:8080/api/v1/salud. Las métricas se ven en la aplicación con la cuenta `operacion01`.

Los logs salen en JSON, una línea por evento. Para leerlos en texto mientras programas, añade `LOG_FORMATO=` (vacío) a tu `.env`.

### Datos de prueba

Con el backend arrancado al menos una vez (es quien crea las tablas), desde la raíz:

```bash
docker compose cp scripts/datos-sinteticos.sql postgres:datos-sinteticos.sql
docker compose exec postgres sh -c 'psql -q -U $POSTGRES_USER -d $POSTGRES_DB -v contrasena=elige-una -f datos-sinteticos.sql'
```

Cambia `elige-una` por tu contraseña para las cuentas de prueba (mínimo 8 caracteres).
Usuarios, casos preparados y cómo volver al estado inicial: [`scripts/README.md`](scripts/README.md).

### Pruebas del backend

```bash
cd backend
./gradlew build          # compila y ejecuta todos los tests
```

Los tests de integración levantan su propio PostgreSQL con Testcontainers (ADR-004), así que
**Docker tiene que estar en marcha** (en Windows, Docker Desktop abierto). No necesitan el `.env`
ni la base de datos de `docker compose`: el contenedor de pruebas se crea y se borra solo.

### 4. Frontend

Con el backend en marcha, en otra terminal:

```bash
cd frontend
npm install              # solo la primera vez o si cambian las dependencias
npm start
```

La aplicación queda en http://localhost:4200 y reenvía `/api` al backend (`proxy.conf.json`).
Para entrar, usa una de las cuentas de prueba (`comercial03`, `almacen01`…) con la contraseña que elegiste al cargar los datos.

### Cola de pedidos sin conexión

Se enciende o se apaga con `colaSinConexion` en `frontend/public/config.json`. En una PWA ya desplegada se cambia en el
`config.json` del servidor, sin generar otra versión: se aplica al volver a abrir la app.

Para probar los cortes de red basta con `npm start` y la opción «Offline» de DevTools. Recargar la página sin red
necesita el build de producción, porque `ng serve` no usa el service worker.

### Pruebas del frontend

```bash
cd frontend
npm test -- --watch=false
```

## Equipo

- David García Torres
- Pau Bonet Ansuategui
- Luigui Fernando Alvarado Ortiz
