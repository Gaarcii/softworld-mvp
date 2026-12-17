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
| `scripts/` | Generación de datos sintéticos |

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

Edita `.env` y pon tu propia contraseña en `POSTGRES_PASSWORD`.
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

### 4. Frontend

_Pendiente._

## Equipo

- David García Torres
- Pau Bonet Ansuategui
- Luigui Fernando Alvarado Ortiz
