# ADR-003: Docker solo para PostgreSQL en desarrollo

- Estado: Aceptada
- Fecha: 2026-12-17
- Requisitos relacionados: R4-03, R4-09, R4-10

## Contexto
R4-03 prohíbe contenedores salvo que un requisito lo justifique. R4-09 exige que alguien ajeno al equipo levante
el entorno siguiendo el README. Instalar y configurar PostgreSQL a mano es distinto en cada sistema
(el equipo mezcla Windows y WSL) y es la principal fuente de "en mi máquina funciona".

## Decisión
Un único `docker-compose.yml` con **solo el servicio de PostgreSQL**, para desarrollo y pruebas.
Backend y frontend se ejecutan desde el IDE / terminal (IntelliJ y `ng serve`), no en contenedores.
Usuario, contraseña y nombre de la base de datos se leen del `.env` de la raíz, que comparten Docker Compose y Spring.

## Justificación frente a R4-03
El contenedor está justificado por **R4-09** (entorno reproducible con un comando) y no introduce complejidad de
operación: no hay orquestación, ni red entre servicios, ni despliegue en contenedores.

## Consecuencias
- (+) `docker compose up -d` deja la base de datos lista, igual para los tres miembros del equipo.
- (+) Misma versión de PostgreSQL en todos los equipos.
- (−) Requiere Docker instalado (documentado en el README).
- Si más adelante hiciera falta arrancar todo con un comando para la entrega o la demo, se evaluará en un ADR nuevo.