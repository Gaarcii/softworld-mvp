# ADR-003: Docker Compose para el entorno (PostgreSQL en desarrollo, entorno completo en demo)

- Estado: Aceptada
- Fecha: 2026-12-15 (decisión del equipo) · documentado el 2026-12-17
- Requisitos relacionados: R4-03, R4-09, R4-10, R4-11, R3-04

## Contexto
R4-03 prohíbe contenedores salvo que un requisito lo justifique. R4-09 exige que alguien ajeno al equipo levante
el entorno siguiendo el README. El plan de UT3 (§9.3) exige además un despliegue en "producción simulada" con
artefacto versionado y rollback ensayado, que se demuestra en el paso 8 de la demo de UT5.
No se usa cloud (decisión del 15/12): todo corre en local.

## Decisión
Docker Compose, con dos usos distintos:

1. **Desarrollo:** `docker-compose.yml` con **solo PostgreSQL**. Backend y frontend se ejecutan desde el IDE
   (IntelliJ y `ng serve`) para depurar y recargar en caliente. Usuario, contraseña, base de datos y puerto se leen
   del `.env` de la raíz, que comparten Docker Compose y Spring.
2. **Demo y producción simulada:** un compose aparte con el entorno completo (PostgreSQL, backend empaquetado como
   imagen versionada y la PWA servida como estático). Es el destino del despliegue y del rollback de UT3.
   Se crea en una tarea posterior, cuando exista el vertical slice.

## Justificación frente a R4-03
- En desarrollo, el contenedor lo justifica **R4-09** (entorno reproducible con un comando) sin añadir operación.
- En demo y producción simulada, lo justifican **R4-11 y R3-04** (el mismo artefacto versionado se despliega
  y se puede volver a la versión anterior). No hay orquestación ni cloud.

## Consecuencias
- (+) `docker compose up -d` deja la base de datos lista, igual para los tres miembros del equipo.
- (+) Misma versión de PostgreSQL en desarrollo, en los tests (ADR-004) y en la demo.
- (+) El rollback se demuestra cambiando la etiqueta de la imagen del backend y volviendo a levantar el servicio.
- (−) Requiere Docker instalado (documentado en el README).