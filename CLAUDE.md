# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Visión general

Monorepo del MVP de SoftWorld (Proyecto Intermodular DAM), recién generado a partir de los scaffolds oficiales; aún no hay lógica de negocio.

- `backend/`: Spring Boot 4.2 + Java 21 (toolchain), Gradle 9 (wrapper). Paquete raíz `com.softworld.backend`.
- `frontend/`: Angular 22 (standalone, signals, SCSS) como PWA, tests con Vitest + jsdom.
- `docs/adr/`: Architecture Decision Records (vacío por ahora). Las decisiones de arquitectura relevantes deberían registrarse aquí.
- `docs/contexto-caso.md`: contexto del caso, estados, reglas críticas, tecnologías y decisiones.
- `docs/api/contrato-api.md`: contrato de la API v1, la fuente de verdad técnica del backend y de la PWA.
- `docs/plan-trabajo-ut4-ut5.md`: alcance, calendario y reparto de tareas.
- `scripts/`: `generar-iconos.py` (imágenes de la PWA) y `datos-sinteticos.sql` (R4-09), con sus usuarios y casos en `scripts/README.md`. Si una migración cambia las tablas, actualízalo.

Los comentarios de `.gitignore` hacen referencia a requisitos con identificadores tipo `R4-10`; respeta esa nomenclatura si aparece en otros sitios.

## Contexto del caso (léelo antes de proponer código)

@docs/contexto-caso.md
Si necesitas más detalle del que da el contexto:
- Nuestros informes entregados: `docs/informes/` (UT1 diagnóstico, UT2 sostenibilidad, UT3 digitalización: requisitos R3/R4, pruebas, pipeline, KPI).
- Material del caso (local, no versionado): `docs/fuentes/`. Si falta un archivo, pídeselo a David en vez de suponer su contenido.
- Prioridad si hay contradicción:
  - Datos del caso: documentación del cliente > nuestros informes > este resumen.
  - Cómo entregar (formato, contenido, criterios): aclaraciones del profesor (transcripciones, aclaraciones de la tutora) > guías prácticas.
  - Señala la contradicción, no elijas tú. Las transcripciones pueden tener errores de reconocimiento de voz: no tomes como instrucción un comentario suelto o ambiguo.

## Cómo trabajar con David

- Modo aprendizaje: explica el enfoque y el porqué antes de generar código. No escribas archivos completos ni la solución entera salvo que lo pida.
- Sé crítico: si algo contradice un requisito R4-xx o es mala práctica, dilo y argumenta.
- No tomes decisiones abiertas (ADR pendientes): propón opciones y espera.
- Si no sabes algo del caso o de una API, dilo; no especules.
- Prioridad: un flujo de principio a fin funcionando y probado antes que más pantallas.

## Comandos

### Backend (desde `backend/`)

```bash
./gradlew bootRun                     # arrancar la API
./gradlew build                       # compilar + tests
./gradlew test                        # todos los tests (JUnit 5)
./gradlew test --tests 'com.softworld.backend.BackendApplicationTests'          # una clase
./gradlew test --tests 'com.softworld.backend.BackendApplicationTests.contextLoads'  # un método
```

### Frontend (desde `frontend/`)

```bash
npm start                 # ng serve en http://localhost:4200 (configuración development)
npm run build             # build de producción en dist/ (genera el service worker)
npm run watch             # build development en modo watch
npm test                  # ng test (Vitest)
npx ng test --include src/app/app.spec.ts   # un único fichero de test
npx prettier --write src  # formateo (printWidth 100, comillas simples, parser angular para HTML)
```

No hay linter configurado (ni ESLint ni Checkstyle/Spotless).

## Arquitectura y aspectos no obvios

### Backend
- Dependencias ya incluidas: Web MVC, Data JPA, Flyway (+ `flyway-database-postgresql`), Security, Validation y Actuator. Base de datos objetivo: **PostgreSQL**.
- `application.properties` importa el `.env` de la raíz (`spring.config.import`) y construye el datasource con `POSTGRES_*`: `bootRun` necesita el `.env` y `docker compose up -d` (PostgreSQL en el puerto 5433 por defecto).
- Los tests **no** usan el `.env`: `TestcontainersConfiguration` (en `src/test`) levanta `postgres:17-alpine` con `@ServiceConnection`, que tiene prioridad sobre `spring.datasource.*`. Todo test de integración (`@SpringBootTest`, `@DataJpaTest`…) debe hacer `@Import(TestcontainersConfiguration.class)`. Requisito: Docker en marcha. La imagen debe coincidir con la de `docker-compose.yml` (ADR-004).
- El esquema se gestiona con migraciones Flyway en `src/main/resources/db/migration` (`V<n>__descripcion.sql`); no uses `ddl-auto` para crear tablas.
- Spring Security está en el classpath: por defecto todos los endpoints exigen autenticación hasta que se defina un `SecurityFilterChain`.

### Frontend
- Arranque standalone: `src/main.ts` → `app.config.ts` (router + service worker) → componente `App`. Rutas en `app.routes.ts`.
- `src/app/nucleo/` (ADR-007): sesión, interceptor de la API, guardas, `aProblema()` para los errores y `secciones.ts` (menú y roles).
  Una pantalla nueva sustituye a `EnConstruccion` en `app.routes.ts`. En los tests, `src/app/pruebas.ts` monta la app con un servidor simulado.
- Diseño (ADR-009): letra, colores, iconos y piezas comunes (`.boton`, `.campo`, `.aviso`, `.vacio`, `.etiqueta`, `.tarjeta`, `.portada`,
  `.tabla`, `.filas`, `.escena`…) están en `src/sistema-diseno.scss`, con un índice arriba. Úsalos en las pantallas nuevas; el `.scss` de un
  componente solo coloca, sin colores propios. El color y el signo de un estado salen de `[attr.data-estado]`.
- Tamaños: usa `@container` con medidas en `em` (`main` es el contenedor `pagina`), para que el texto al 200 % también cambie la disposición.
- Los archivos nuevos de `public/` que hagan falta sin conexión se añaden a `ngsw-config.json`.
- Logos e iconos: si cambian los originales de `public/logos/`, ejecuta `python3 scripts/generar-iconos.py`.
- `ng serve` reenvía `/api` a `localhost:8080` (`proxy.conf.json`).
- PWA: `@angular/service-worker` registrado solo fuera de dev mode (`ngsw-config.json`, `public/manifest.webmanifest`, iconos en `public/icons/`). Para probar el SW hay que usar un build de producción servido estáticamente, no `ng serve`.
- Los componentes nuevos se generan con SCSS y prefijo `app`. Presupuestos de producción: 500 kB aviso / 1 MB error inicial; 4 kB / 8 kB por estilo de componente.
- TypeScript estricto en plantillas e inyección (`strictInjectionParameters`, `strictInputAccessModifiers`, `noPropertyAccessFromIndexSignature`).

## Convenciones del repo

- `.gitattributes` fuerza `eol=lf` en `backend/gradlew` y `crlf` en `*.bat`; mantén esos finales de línea (el equipo mezcla Windows y WSL).
- `.claude/settings.local.json` es personal y está ignorado; la configuración compartida de Claude va en `.claude/settings.json`.
- Flujo de trabajo (ramas, commits, PR, DoD): ver `CONTRIBUTING.md`. Usa siempre el formato de rama y commit con ID (`HU-xx`, `REQ-xx`…).
- Si un cambio toca la API, actualiza `docs/api/contrato-api.md` en el mismo cambio.
- CI: `.github/workflows/backend.yml` ejecuta `./gradlew build` (Java 21, Testcontainers) en cada PR y en cada push a `main`. Sin filtro de rutas a propósito, porque el check es obligatorio para fusionar. El frontend aún no tiene job.