# ADR-001: Monolito modular con paquetes por módulo de negocio

- Estado: Aceptada
- Fecha: 2026-12-17
- Requisitos relacionados: R4-03, R4-01, R4-02, DEF-DAM-01

## Contexto
La documentación del cliente de UT4 (§6) plantea tres escenarios: A) monolito modular, B) backend común con
clientes web/móvil diferenciados y C) servicios separados. Nuestro plan de UT3 fijó R4-03: no introducir
microservicios, cloud ni contenedores salvo que un requisito lo justifique.
El MVP cubre un único flujo (pedido → reserva → estado), lo desarrolla un equipo de 3 y la regla crítica
(un pedido no se duplica y una reserva no se confirma dos veces) necesita que pedido y reserva cambien de estado de forma consistente.

## Alternativas
- **A. Monolito modular**: un solo backend desplegable, organizado en módulos con límites internos.
- **B. Backend común + clientes diferenciados**: mismo backend, pero con apps distintas para comercial y almacén.
- **C. Servicios separados**: un servicio de pedidos y otro de stock/reservas.

## Decisión
Escenario **A**, con un único cliente (la PWA, ver ADR-002) que sirve a comercial y almacén según su rol.
El backend se organiza **por módulo de negocio**, no por capas:

    com.softworld.backend
    ├─ pedidos/      alta idempotente por id_origen, estados de sincronización
    ├─ reservas/     confirmar / rechazar, sin doble confirmación
    ├─ clientes/     consulta (solo lectura en el MVP)
    ├─ productos/    consulta y disponibilidad
    ├─ seguridad/    usuarios, roles, autenticación
    └─ compartido/   ID de correlación, gestión de errores, utilidades comunes

Dentro de cada módulo: `api` (controladores y DTO), `dominio` (entidades y reglas), `servicio` y `repositorio`.

**Regla de límites:** un módulo solo usa los **servicios** públicos de otro módulo, nunca su repositorio ni sus entidades directamente.

## Por qué no B ni C
- **C** añade red, consistencia distribuida y operación de varios servicios para un único flujo.
  Justo el error que la documentación del cliente de UT4 (§61) pide evitar: "separar servicios sin necesidad". Incumple R4-03.
- **B** no aporta nada al MVP: comercial y almacén usan la misma PWA con vistas por rol. Si en el futuro
  hace falta una app de almacén distinta, el backend modular ya la soporta sin cambios: B es una evolución de A, no una alternativa excluyente.

## Consecuencias
- (+) Transacción local: pedido y reserva cambian de estado en la misma transacción de base de datos.
  Esto facilita evitar la doble reserva (DEF-DAM-01) y la idempotencia (R4-01).
- (+) Un solo artefacto que construir, versionar y desplegar (R4-11). Depuración directa.
- (+) Un pedido se sigue de principio a fin con un único ID de correlación en un único log (R4-02).
- (−) Riesgo de acoplamiento si no se respeta la regla de límites. Mitigación: revisión en cada PR y,
  más adelante, un test de arquitectura que falle si un módulo accede al repositorio de otro.
- (−) Escala de forma conjunta. Aceptable: el MVP no tiene requisitos de carga que lo justifiquen.