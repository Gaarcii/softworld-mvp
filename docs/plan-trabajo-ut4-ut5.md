# Plan de trabajo UT4 y UT5 · SoftWorld Solutions

Entrega final prevista: 8 de enero de 2027\. El campus indica el 12 de enero y la tutora lo tiene que confirmar; planificamos para el 8 y, si finalmente es el 12, esos días quedan como margen. Las defensas son del 11 al 15 de enero, en franjas de 15 minutos por grupo.

Este plan recoge qué hay que entregar, qué decisiones hay que cerrar antes de empezar, el calendario y las tareas de cada apartado. Las tecnologías y el resto de decisiones de partida quedaron cerradas el 15 de diciembre («Decisiones tomadas el 15 de diciembre»). El reparto de tareas está en el último apartado.

# Qué se entrega

Según la presentación de la clase 6, la entrega final tiene tres partes:

* Memoria final en PDF: un único documento que integra UT1, UT2, UT3 y UT4, actualizado y coherente, con los anexos técnicos necesarios. Su contenido es el índice de la guía práctica de UT4.  
* Producto y documentación: el prototipo o la aplicación, con un README que explique cómo ejecutarlo, una guía de usuario y la documentación técnica. Pueden ir en los anexos de la memoria o en archivos aparte.  
* Materiales de UT5: presentación ejecutiva, ficha de decisión, guion y evidencias de la demo, plan de contingencia, banco de preguntas, plan y acta de negociación, registro de ensayos, acta final y enlace al vídeo comercial (2 a 3 minutos, subido a Drive o YouTube).

Peso en la nota (convocatoria ordinaria): memoria y vídeo 60 %, actividades 1 a 3 30 %, defensa 10 %. Si un miembro no asiste a la defensa sin causa justificada, la nota del proyecto es un 4\.

# Decisiones que hay que cerrar primero

Todo lo demás depende de estas decisiones. Quedaron cerradas el 15 de diciembre: el detalle está en «Decisiones tomadas el 15 de diciembre», justo debajo de esta tabla.

| Decisión | Qué hay que decidir | Información de partida | Fecha límite |
| :---- | :---- | :---- | :---- |
| Canal del cliente | Web responsive, PWA, móvil nativo, escritorio o una combinación, justificando cada canal | Doc. cliente UT4 (apartados 2 y 6), material teórico UT4 (apartado 30), consulta pendiente a la tutora | 18 dic |
| Tecnologías | Lenguajes, frameworks, base de datos y herramientas | Lo que domina cada miembro del equipo; la Dirección no ha aprobado ninguna tecnología | 18 dic |
| Alcance del MVP y del vertical slice | Qué historias entran en el MVP, cuáles van al vertical slice, cuáles solo al prototipo navegable y cuáles quedan fuera | HU-01 a HU-06 (doc. cliente UT4), REQ-01 a REQ-10 (UT1), requisitos R4-01 a R4-12 (UT3, apartado 13.1) | 18 dic |
| Tratamiento del trabajo sin conexión | Cómo se mantiene el hilo de UT1 a UT3 (pedido duplicado tras reconexión, INC-01) si HU-06 figura como pendiente en UT4 | UT1 (apartados 7 a 9), UT2 (K2), UT3 (M1, R4-01, R4-04) | 18 dic |
| Arquitectura | Escenario A, B o C, con matriz ponderada y ADR | Doc. cliente UT4 (apartado 6), R4-03 de UT3 | 18 dic |
| Presupuesto | Si los 12.000 € de UT2 y los 15.000 € de UT3 están dentro de los 42.000 € del MVP y el piloto o van aparte | UT1 (apartado 9), UT2, UT3 (supuesto S-19), doc. cliente UT4 (apartado 11\) | 18 dic |
| Reparto de tareas | Quién se encarga de cada bloque de la memoria, del desarrollo y de UT5 | Propuesto al final de este plan; se confirma en la reunión | 18 dic |

## Decisiones tomadas el 15 de diciembre

Las decisiones de la tabla anterior quedan cerradas así. El contrato de la API recoge las que le afectan.

| Decisión | Qué se ha decidido | Por qué |
| :---- | :---- | :---- |
| Canal del cliente | Una sola PWA responsive, instalable y sin tiendas: el comercial la usa en el móvil y el almacén en escritorio o tableta. La pantalla del almacén mantiene atajos de teclado. | El material teórico UT4 (apartado 30\) admite un único canal, y la PWA da distribución y actualización sin tienda. La demo no se publica en tiendas (doc. cliente UT4, apartado 5\) y el flujo no usa sensores del móvil. La tutora acepta la PWA. Además, quita la limitación de StockControl, que solo funciona en Windows. Los atajos se mantienen porque el almacén ya trabaja con ellos (UT1, apartado 3). |
| Tecnologías | Backend en Java 21 con Spring Boot (Spring Security con JWT, Spring Data JPA, Flyway para las migraciones y springdoc para publicar el OpenAPI). Base de datos PostgreSQL. Interfaz en Angular con @angular/pwa e IndexedDB. Pruebas con JUnit, Testcontainers, Playwright y axe-core. Entorno con Docker Compose. Repositorio y pipeline en GitHub y GitHub Actions. Sin servicios cloud: el entorno de demo y la producción simulada corren en local con Docker Compose. | Java y PostgreSQL son los del ciclo y Angular genera la PWA con un comando. Flyway permite migraciones compatibles con la versión anterior (R4-05). Testcontainers prueba la idempotencia contra el mismo PostgreSQL que se despliega (R3-05). Docker Compose deja el entorno reproducible desde el README (R4-09). Ninguna herramienta tiene coste, y no se contrata cloud, que la UT2 condicionó a la matriz de compra (M5). |
| Alcance del MVP y del vertical slice | Vertical slice, con código real de la interfaz a la base de datos: acceso nominativo con roles, búsqueda y ficha de cliente, HU-01 (crear pedido validando la disponibilidad, con idempotencia), estado y seguimiento del pedido para el comercial, HU-02 (bandeja del almacén para confirmar o rechazar) y salud y métricas. Prototipo navegable: HU-03 para el cliente final, HU-04 (soporte) y HU-05 (Dirección). Fuera: cancelación de pedidos, confirmación parcial, preparación, envío, facturación, notificaciones, IA e integración con StockControl. | Es el flujo elegido en la UT1 (apartado 8.1) y cubre los ocho pasos de la demo de la UT5. La cancelación se queda fuera porque el paso 8 de la demo («cerrar o revertir») se demuestra con el rollback del despliegue de la UT3 (apartado 9.3), que hay que preparar igualmente. Además, la capacidad es limitada con Pau fuera del 19 de diciembre al 2 de enero. |
| Tratamiento del trabajo sin conexión | HU-06 entra acotada a la excepción que definió la UT1: la pérdida de conexión durante el registro. Si no hay red al guardar, el pedido queda en una cola en IndexedDB y se envía solo al volver la conexión, siempre con el mismo identificador de origen. Para crear un pedido sin red, el cliente y los productos tienen que haberse consultado antes con conexión. La disponibilidad se valida al sincronizar y, si ya no hay stock, el pedido pasa a conflicto. La cola se activa con un interruptor en la configuración de la PWA (R4-11). Trabajar una jornada entera sin conexión queda fuera. | Mantiene el hilo INC-01, K2, M1 y R4-01, y es la excepción más clara para la demo: cortar la red, guardar, reconectar y comprobar que no hay duplicados. El trabajo sin conexión completo depende de datos que el cliente no ha dado: frecuencia y contexto del uso sin red (supuesto S-09 de la UT1). |
| Arquitectura | Escenario A, monolito modular: un backend con cinco módulos (acceso, clientes, catálogo y stock, pedidos y reservas, operación) y una API REST v1, más un único cliente PWA. Un módulo solo llama a otro a través de su servicio, nunca leyendo sus tablas. Se documenta como ADR-01. Fuente del stock: en el MVP y el piloto, el stock de los productos del piloto vive en la nueva plataforma, cargado con el script de datos sintéticos como si fuera una importación desde StockControl. StockControl no se retira ni se modifica, y el adaptador con él entra en el roadmap como condición para ampliar el piloto. | El pedido y la retención de stock se guardan en una sola transacción (contrato de la API, D-04 y D-07), y eso es sencillo con una base de datos y un solo despliegue. R4-03 no permite servicios separados sin un requisito que los justifique y el equipo es de tres. El escenario B no aporta nada con un solo cliente, y el C añade red, datos repartidos y operación sin necesidad (doc. cliente UT4, apartado 6). La fuente del stock respeta la decisión de la UT2 de encapsular StockControl antes que sustituirlo, y se declara como reserva ante Dirección en la UT5. |
| Presupuesto | Un solo techo de 42.000 € para el MVP y el piloto. Los 12.000 € de la UT2 y los 15.000 € de la UT3 no se suman: ese trabajo se reparte en las partidas de la UT4 sin contarlo dos veces (M1 en desarrollo, M2 en UX/UI, pipeline y entornos de la UT3 en desarrollo y QA, formación en transición). Sin cloud, el coste recurrente es solo tiempo interno de mantenimiento. Si no cabe, se reduce el alcance y no se sube el techo. | Es la lectura más prudente del supuesto S-19 de la UT3: si cabe en 42.000 €, también cabe si al final los importes eran aparte. Las ofertas del cliente suman entre 29.500 y 44.800 € sin cloud (doc. cliente UT4, apartado 11), así que hay que ajustarse a la parte baja de los rangos. Se declara como reserva en la negociación de la UT5. |
| Reparto de tareas | Se mantiene el reparto del final de este plan con dos ajustes. David se queda la cola sin conexión y la pantalla de estado y seguimiento del pedido, porque van con HU-01. Fernando hace además el prototipo navegable de HU-03, HU-04 y HU-05. | Lo que bloquea a los demás (base común, contrato de la API y modelo de datos) lo entrega David antes del 19 de diciembre. |
| Cambios para el registro de coherencia | Pau los anota en el apartado 3 de la memoria: R4-04 pasa a dos estados separados, el del pedido y el de sincronización; REQ-09 pasa de SQLite a IndexedDB; REQ-05 deja de enviar el pedido a StockControl y lo pone en la bandeja del almacén de la nueva plataforma; HU-06 entra acotada. | La guía práctica UT4 pide indicar en cada decisión revisada la evidencia nueva y su efecto. El detalle está en el contrato de la API, apartados 2, 6.3 y 15\. |

# Calendario

| Fechas | Objetivo | Resultado al final del periodo |
| :---- | :---- | :---- |
| 15 a 18 dic | Cerrar decisiones y preparar la base | Decisiones de la tabla anterior tomadas. Registro de coherencia, visión y MVP, backlog, modelo de datos conceptual y lógico y contrato de la API en borrador. Repositorio creado con su estructura |
| 19 a 28 dic | Desarrollo y primeros borradores | Vertical slice en desarrollo, prototipo navegable del resto del alcance y borrador de los apartados 4 a 10 de la memoria |
| 29 dic a 3 ene | Integración, pruebas y preparación de UT5 | Vertical slice funcionando de extremo a extremo, pruebas con evidencias, despliegue y rollback demostrados, costes, roadmap y KPI. Demo grabada como alternativa. Borrador de la presentación y del guion del vídeo |
| 4 a 8 ene | Cierre y entrega | Memoria integrada de UT1 a UT4 revisada, README y guía de usuario, materiales de UT5, vídeo comercial publicado, ensayo cronometrado y entrega en el campus |
| 9 a 15 ene | Defensa | Ensayos finales y defensa en la franja reservada |

# UT4: tareas por apartado de la memoria

Los apartados siguen el índice de la guía práctica de UT4. La columna «Depende de» indica qué tiene que estar avanzado antes.

| Apartado | Qué hay que hacer | Depende de |
| :---- | :---- | :---- |
| 1\. Portada y equipo | Portada, integrantes e índice | Ninguno |
| 2\. Resumen ejecutivo | Problema, usuarios, producto, alcance, arquitectura, coste y decisión solicitada. Diferenciar MVP, piloto, producto futuro y fuera de alcance. Declarar condiciones y reservas | Todos los apartados (se redacta al final) |
| 3\. Registro de coherencia UT1-UT3 | Tabla con cada decisión previa: si se mantiene o cambia, evidencia nueva, impacto y documento afectado. Al menos problema y MVP de UT1, medidas de UT2 y proceso y controles de UT3 | Informes de UT1 a UT3 y doc. cliente UT4 |
| 4\. Visión de producto y MVP | Problema, usuarios, propuesta de valor, flujo de extremo a extremo del MVP, fuera de alcance e hipótesis que se validarán | 3 |
| 5\. Requisitos y trazabilidad | Backlog definitivo (ID, historia o requisito, prioridad, aceptación, release, trazabilidad) que unifique REQ, R3, R4 y HU. Matriz necesidad, requisito, diseño, implementación, prueba y resultado | 4 |
| 6\. Comparación arquitectónica | Matriz con pesos (valor del MVP, mantenibilidad, datos, seguridad, operación, coste y salida) para los escenarios A, B y C. ADR con contexto, alternativas, decisión, consecuencias y revisión | 5 |
| 7\. Arquitectura TO BE | Diagramas de contexto, contenedores o componentes y dependencias. Tabla de módulos con responsabilidad, entrada y salida, datos, dependencia y control. Servicios externos y su alternativa. Separar diseño lógico de tecnología concreta | 6 |
| 8\. Modelo de datos e integración | Entidades (cliente, producto, pedido, reserva, incidencia, usuario y rol) con ID, reglas, relaciones, fuente, acceso y retención. Contratos de la API (operación, entrada, salida, error, seguridad, versión). Integraciones candidatas y estrategia de migración | 7 |
| 9\. UX/UI y accesibilidad | Mapa de navegación, flujos prioritarios, wireframes, prototipo navegable y sistema de diseño (componentes, variantes, tokens). Estados de carga, vacío, error, sin conexión y confirmación. Pruebas de usuario simuladas por perfil | 4 y 8 |
| 10\. Seguridad y privacidad | Tabla de riesgos (activo, control preventivo, control detectivo, respuesta, evidencia) con los siete riesgos del cliente. Matriz de permisos de comercial, almacén, soporte y administración | 8 |
| 11\. Calidad y pruebas | Plan por niveles: unitario, integración, sistema, aceptación, accesibilidad, seguridad y rendimiento. Tabla requisito o riesgo, prueba, datos, entorno, criterio y evidencia | 5 y 10 |
| 12\. Prototipo y vertical slice | Qué recorre el prototipo y qué recorre el slice (interfaz, lógica, persistencia y contrato), datos sintéticos reproducibles, demo de caso normal y de excepción, límites y criterios de aceptación | Desarrollo |
| 13\. Despliegue y operación | Fases de construcción, pruebas, demo y piloto con entorno, artefacto, validación, rollback y responsable, coherentes con los entornos y el pipeline de UT3 | 12 |
| 14\. Costes, riesgos y roadmap | Costes de diseño, desarrollo, QA, servicios y transición con rango, supuesto, recurrente y sensibilidad, dentro del límite de 42.000 € más el recurrente; incluir horas internas, contingencia y salida. Riesgos del plan. Roadmap de las fases 0 a 4 con entrada, salida y contingencia | 5 y 7 |
| 15\. KPI y aceptación | Éxito de tarea, defectos reabiertos, tiempo de ciclo, errores de sincronización y barreras críticas con fórmula, fuente, línea base, umbral y decisión, reutilizando los nombres de UT2 y UT3. Acta de aceptación del MVP | 11 |
| 16\. Conclusiones | Decisión que debe aprobar Dirección, condiciones del piloto, reservas, riesgos aceptados, datos pendientes y qué se demostrará en UT5 | Todos los apartados |
| 17\. Bibliografía y anexos | Bibliografía en APA 7\. Anexos obligatorios: backlog y trazabilidad, ADR y diagramas, modelo de datos, contratos y API, prototipo y sistema de diseño, pruebas y evidencias, riesgos, costes y roadmap, KPI y acta de aceptación | Todos los apartados |

Además, la memoria final tiene que incluir el contenido de UT1, UT2 y UT3 actualizado, incorporando las observaciones de la tutora a cada actividad.

# Desarrollo: qué hay que construir

Bloques de trabajo técnico, independientes de las tecnologías que se elijan:

* Repositorio con estructura común y entorno reproducible a partir del README, con una plantilla de configuración sin secretos.  
* Script versionado de datos sintéticos con el volumen del doc. cliente UT4 (60 clientes, 120 productos, 180 pedidos, 240 líneas, 35 incidencias y 12 usuarios) y los casos de reconexión, conflicto, pedido repetido y stock insuficiente.  
* Persistencia con migraciones compatibles con la versión anterior.  
* Lógica de negocio: crear pedido validando la disponibilidad, confirmar o rechazar la reserva sin doble confirmación, transiciones de estado controladas y registradas, y no duplicar un pedido que llega con el mismo identificador de origen.  
* API versionada con un formato de error común.  
* Autenticación nominativa y autorización por rol con mínimo privilegio.  
* Interfaz de los perfiles del MVP con todos sus estados y criterios de accesibilidad (teclado, foco, contraste, escalado al 200 % y mensajes de error).  
* Logs con el identificador del pedido y sin datos personales, y al menos una métrica visible para la demo.  
* Pruebas de cada nivel del apartado 11 con sus evidencias.  
* Artefacto versionado, despliegue y rollback demostrables.  
* README, guía de usuario y documentación técnica.

Dato que falta: en el doc. cliente UT4 la entidad Producto no tiene campo de stock, y sin él no se puede validar la disponibilidad. Hay que registrarlo como supuesto.

# UT5: tareas

Los materiales siguen el índice de la guía práctica de UT5 y la documentación del cliente de UT5.

| Material | Qué hay que hacer | Depende de |
| :---- | :---- | :---- |
| Decisión y audiencia | Formular qué se pide aprobar (aprobar, aprobar con condiciones, aplazar o rechazar el MVP y el piloto). Tabla de audiencia, interés, mensaje, evidencia y objeción para los seis miembros del comité | Resumen ejecutivo de UT4 |
| Narrativa ejecutiva | Diez diapositivas: decisión, problema, MVP, flujo, arquitectura y datos, calidad, demo, costes, roadmap y cierre, cada una con su pregunta, mensaje y evidencia | Memoria UT4 |
| Diseño visual | Diapositivas legibles y trazables: diagramas, capturas y datos con fuente | Narrativa |
| Guión de demo | Los ocho pasos del doc. cliente UT5 (acceso con rol comercial, crear pedido, disponibilidad, confirmar reserva, seguimiento, excepción, métrica o log, cerrar o revertir) con acción, resultado esperado, evidencia y tiempo. Versión identificada, datos ficticios, sin secretos, rollback preparado y alternativa en vídeo o capturas | Vertical slice terminado |
| Plan de contingencia | Respuesta a la incidencia obligatoria DEF-DAM-01 (PED-0180: la interfaz dice confirmada y la persistencia dice pendiente tras un timeout) con hecho, hipótesis, comprobación, decisión y registro. Decisión para DEF-02 a DEF-08 | Diseño de reserva y observabilidad |
| Banco de preguntas | Respuesta directa, evidencia, límite y acción para las ocho objeciones y las ocho preguntas críticas del doc. cliente UT5 | Memoria UT4 |
| Negociación | Objetivo, mínimo, BATNA, concesión, reserva y cierre para alcance, precio, soporte, SLA, datos, accesibilidad y sostenibilidad | Costes y roadmap de UT4 |
| Registro de ensayos | Ensayos cronometrados con hallazgo, cambio, responsable y verificación | Presentación y demo |
| Acta final | Decisión, alcance aprobado, condiciones, reservas, acciones, responsables, fechas y evidencias | Negociación |
| Vídeo comercial | De 2 a 3 minutos: problema, solución, funcionamiento general, valor y cierre, sin detalle técnico. Subido a Drive o YouTube, con el enlace en los materiales de UT5 | Producto funcionando |

Indicaciones de la tutora para la defensa (clase 6): 15 minutos por grupo, de los que unos 12 son útiles. Ir al grano y centrarse en una demo bien preparada, con el vídeo como plan B si falla el directo. No hace falta enseñar la base de datos ni explicar la sostenibilidad, porque eso ya lo habrá leído en la memoria.

# Reparto de tareas

El trabajo se reparte en tres bloques, uno por persona. El desarrollo se divide por historias y no por capas: cada persona que programa hace su historia completa, del backend a la interfaz, con sus pruebas. Así se sigue la indicación de la tutora de terminar una funcionalidad de principio a fin antes de pasar a la siguiente.

**Disponibilidad:** Pau no está disponible del 19 de diciembre al 2 de enero por viaje, aunque podrá hacer tareas de documentación a ratos. Fernando tiene disponibilidad parcial. Por eso las tareas que bloquean a los demás se cierran antes del 19 de diciembre y el alcance del vertical slice es el mínimo que pide la documentación del cliente.

## David: desarrollo y operación

* **Base común (15 a 20 de diciembre):** estructura del repositorio, proyecto de backend y de interfaz, base de datos y migraciones con todas las entidades, autenticación y roles, navegación, formato de errores y convenciones de la API.  
* **Historia HU-01, completa:** crear pedido validando la disponibilidad, idempotencia por identificador de origen (R4-01) y pantallas del comercial (buscar cliente, crear pedido y ver su estado), con sus pruebas unitarias y de integración.  
* **Operación:** logs y métrica para la demo, artefacto versionado, despliegue y rollback.  
* **Memoria:** 8 Modelo de datos e integración (incluye el contrato de la API), 10 Seguridad y privacidad y 13 Despliegue y operación.  
* **Documentación:** README y documentación técnica.  
* **UT5:** guion de la demo, grabación de la demo de respaldo y plan de contingencia (incidencia DEF-DAM-01 y DEF-02 a DEF-08).

## Fernando: desarrollo, experiencia de usuario y calidad

* **Antes del 19 de diciembre:** wireframes de los flujos del MVP y script de datos sintéticos, incluidas reservas pendientes para poder desarrollar HU-02 sin esperar a HU-01.  
* **Historia HU-02, completa:** lista de reservas pendientes, confirmar o rechazar sin doble confirmación y pantallas del almacén con diálogo de confirmación, con sus pruebas unitarias y de integración.  
* **Calidad:** pruebas de extremo a extremo y de accesibilidad, y recopilación de las evidencias de todas las pruebas.  
* Prototipo navegable del resto del alcance y sistema de diseño.  
* **Memoria:** 9 UX/UI y accesibilidad, 11 Calidad y pruebas, 12 Prototipo y vertical slice y 15 KPI y aceptación.  
* **Documentación:** guía de usuario, a partir de las pantallas terminadas.

## Pau: producto, viabilidad y defensa

* **Antes del 19 de diciembre:** 3 Registro de coherencia UT1-UT3, 4 Visión de producto y MVP y 5 Requisitos y trazabilidad, porque el desarrollo depende de ellos.  
* **Durante el periodo central, a ratos:** 6 Comparación arquitectónica y ADR, 7 Arquitectura TO BE y 14 Costes, riesgos y roadmap, y borradores del banco de preguntas y de la negociación.  
* **Del 3 al 8 de enero:** 2 Resumen ejecutivo, 16 Conclusiones, 17 Bibliografía y anexos, portada e integración de UT1, UT2 y UT3 en la memoria final. La tutora no ha pedido correcciones en UT1 ni en UT2, así que solo se cambia lo que afecte a la coherencia con UT4; las observaciones de UT3 se incorporan cuando se corrija.  
* **Repositorio:** ADR, diagramas de arquitectura y backlog en Markdown. Se pueden editar desde el navegador con el editor web, sin depender del equipo propio.  
* **UT5:** decisión y audiencia, narrativa ejecutiva y diseño de la presentación, banco de preguntas, plan y acta de negociación, acta final y guion del vídeo comercial.

## Tareas comunes

* Tabla de decisiones y contrato de la API cerrados el 15 de diciembre, incluido cómo cambia el estado del pedido al confirmar o rechazar la reserva. Cada uno lee el contrato antes de empezar su historia.  
* Punto de control el 2 de enero: si algún apartado está sin empezar, se reparte entre los tres esa semana.  
* HU-03: el seguimiento del pedido para el comercial va con HU-01 (David); la versión para el cliente final queda en el prototipo navegable (Fernando).  
* Grabación y publicación del vídeo comercial.  
* Ensayos cronometrados de la defensa y su registro.  
* Revisión cruzada: cada persona revisa los apartados de otra antes del 6 de enero.  
* Asistencia a la defensa de los tres.

## Flujo de trabajo en el repositorio

* Los tres hacen commits: código, pruebas y documentación técnica en Markdown.  
* Ramas cortas con el identificador de la tarea, por ejemplo feat/HU-01-crear-pedido o docs/ADR-01-arquitectura, como se definió en UT3.  
* Nada entra en main sin un pull request revisado por una persona distinta del autor. Del 19 de diciembre al 2 de enero, las revisiones son entre David y Fernando.  
* El historial de commits y de revisiones sirve como evidencia en el registro de coherencia y en el apartado 13\.