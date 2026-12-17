# ADR-004: Tests de integración con Testcontainers (PostgreSQL real)

- Estado: Aceptada
- Fecha: 2026-12-17
- Requisitos relacionados: R3-05, R4-01, R4-05

## Contexto
Las pruebas críticas del MVP son de integración: que el servidor no duplique un pedido al reintentar (R4-01, R3-05)
y que las migraciones Flyway funcionen y sean compatibles (R4-05).

## Alternativas
- **H2 en memoria**: rápido y sin dependencias, pero es otra base de datos. Su SQL y su comportamiento no son los de
  PostgreSQL, y las migraciones escritas para Postgres pueden fallar o comportarse distinto.
- **Testcontainers**: levanta un PostgreSQL real en Docker durante los tests.

## Decisión
**Testcontainers** con la misma imagen de PostgreSQL que el `docker-compose.yml`.

## Consecuencias
- (+) Se prueba contra el mismo motor que en desarrollo: la restricción de unicidad de `id_origen`,
  en la que se apoya la idempotencia, se comprueba de verdad.
- (+) Las migraciones Flyway se ejecutan en cada test de integración (evidencia para R4-05).
- (−) Los tests de integración necesitan Docker en marcha y son más lentos que con H2.
  Los tests unitarios (reglas de dominio) siguen sin base de datos.