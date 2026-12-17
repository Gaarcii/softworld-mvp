# ADR-001: Monolito modular con cinco módulos de negocio

- Estado: Aceptada
- Fecha: 2026-12-15 (decisión del equipo) · documentado el 2026-12-17
- Requisitos relacionados: R4-03, R4-01, R4-02, DEF-DAM-01
- Relacionado: `docs/api/contrato-api.md` (D-04, D-07, D-10, D-11) y `docs/plan-trabajo-ut4-ut5.md`

## Contexto
La documentación del cliente de UT4 (§6) plantea tres escenarios: A) monolito modular, B) backend común con
clientes web/móvil diferenciados y C) servicios separados. Nuestro plan de UT3 fijó R4-03: no introducir
microservicios, cloud ni contenedores salvo que un requisito lo justifique.
El vertical slice cubre un único flujo (crear pedido validando la disponibilidad → el almacén confirma o rechaza la reserva),
lo desarrolla un equipo de 3, y el contrato de la API exige que el pedido, sus reservas, el stock retenido y el historial
se guarden en una sola transacción (D-04, D-07).

## Alternativas
- **A. Monolito modular**: un solo backend desplegable, organizado en módulos con límites internos.
- **B. Backend común + clientes diferenciados**: mismo backend, con apps distintas para comercial y almacén.
- **C. Servicios separados**: por ejemplo, un servicio de pedidos y otro de stock.

La comparación ponderada (valor del MVP, mantenibilidad, datos, seguridad, operación, coste y salida) está en el
apartado 6 de la memoria de UT4.

## Decisión
Escenario **A**: un backend con una API REST v1 y un único cliente PWA (ADR-002) que usan comercial y almacén según su rol.

El backend se organiza en **cinco módulos de negocio** y un paquete técnico común:

    com.softworld.backend
    ├─ acceso/       login, JWT, usuarios y roles (COMERCIAL, ALMACEN, ADMINISTRACION, SOPORTE, OPERACION)
    ├─ clientes/     búsqueda y ficha de cliente (solo lectura en el MVP)
    ├─ catalogo/     productos y stock (stockFisico, stockRetenido, disponible)
    ├─ pedidos/      pedidos y reservas: creación idempotente por idOrigen, confirmar/rechazar reserva, historial
    ├─ operacion/    salud y métricas
    └─ compartido/   técnico, no de negocio: formato de error (Problem Details), X-Correlation-Id, configuración común

Pedidos y reservas van en el **mismo módulo** porque una reserva no existe sin su pedido, cambia siempre con él (D-03)
y se guarda en la misma transacción.

**Regla de límites:** un módulo solo llama a otro a través de su **servicio** público, nunca leyendo sus tablas
ni usando su repositorio o sus entidades directamente.
Ejemplo: `pedidos` retiene stock llamando al servicio de `catalogo`, dentro de su transacción.

## Por qué no B ni C
- **C** añade red, datos repartidos y operación de varios servicios para un único flujo, y rompe la transacción única
  pedido + stock. La documentación del cliente de UT4 (§61) pide evitar "separar servicios sin necesidad". Incumple R4-03.
- **B** no aporta nada con un solo cliente. Si en el futuro hiciera falta una app de almacén distinta, el backend ya
  la soporta sin cambios: B es una evolución de A.

## Fuente del stock (D-11)
En el MVP y el piloto, el stock de los productos del piloto vive en la nueva plataforma, cargado con el script de datos
sintéticos como si fuera una importación desde StockControl. StockControl no se retira ni se modifica. El adaptador
con StockControl entra en el roadmap como condición para ampliar el piloto.

## Consecuencias
- (+) Transacción local: pedido, reservas, stock e historial se guardan juntos o no se guarda nada.
  Esto permite la idempotencia (R4-01) y evitar la doble confirmación (DEF-DAM-01).
- (+) Un solo artefacto que construir, versionar y desplegar (R4-11). Depuración directa.
- (+) Un pedido se sigue de principio a fin con un único correlationId en un único log (R4-02).
- (−) Riesgo de acoplamiento si no se respeta la regla de límites. Mitigación: revisión en cada PR y,
  más adelante, un test de arquitectura que falle si un módulo accede al repositorio de otro.
- (−) Escala de forma conjunta. Aceptable: la carga de referencia son 12 usuarios simultáneos (supuesto S-39).