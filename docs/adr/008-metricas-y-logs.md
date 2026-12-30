# ADR-008: Métricas en memoria y una línea de log JSON por petición

- Estado: Aceptada
- Fecha: 2026-12-30
- Requisitos relacionados: R4-02, R4-03, R4-06, R4-11, K1, K2, S-33
- Relacionado: `docs/api/contrato-api.md` (§7.8, §9.1 y §10), ADR-001, ADR-006

## Contexto
El contrato fija qué devuelven `GET /salud` y `GET /operacion/metricas` y qué campos lleva cada línea de log. No dice dónde
se guardan los contadores, desde cuándo cuentan ni quién escribe la línea.

## Decisiones

### 1. Lo que está en la base de datos se cuenta allí, y lo demás en memoria
- **Base de datos:** pedidos por estado, duplicados y pendientes de más de 30 minutos. El módulo `operacion` los pide al
  servicio público `ServicioIndicadoresPedidos`, sin tocar las tablas de `pedidos` (ADR-001).
- **Memoria:** reenvíos absorbidos, errores y tiempos de respuesta. Empiezan de cero en cada arranque, y la respuesta dice
  desde cuándo cuentan (`contandoDesde`). Vale mientras haya una sola instancia, como el límite de accesos (ADR-006).

`pedidosDuplicados` siempre es 0 mientras exista el `UNIQUE` de `id_origen`. Aun así se calcula sobre los datos, porque es
la comprobación de K2. La prueba de que el control trabaja es `reenviosAbsorbidos`.

Alternativas descartadas: Prometheus y Grafana (dos servicios más que desplegar para una pantalla, en contra de R4-03) y
guardar cada petición en una tabla (una escritura más por petición).

### 2. Un filtro mide todas las peticiones
`FiltroRegistro` mide cada petición y avisa con el evento `PeticionAtendida`, que escucha `operacion`. Los demás módulos no
saben que existen las métricas, y una operación nueva se mide sola. Un reenvío se distingue de un pedido nuevo por el `200`
en lugar del `201` (contrato §9.1).

- Los percentiles solo cuentan respuestas correctas: rechazar es rápido y mejoraría el dato.
- `GET /salud` no cuenta en los errores 5xx: se consulta cada pocos segundos, y una sola caída parecerían cientos.

### 3. Una línea de log por petición
Cada módulo anota lo que sabe con `RegistroPeticion.anotar(Evento, campos)` y el filtro escribe la línea al terminar, cuando
ya se conocen la duración y el resultado. **No se escribe el evento con `log.info`.** En HU-02:

    RegistroPeticion.anotar(Evento.RESERVA_CONFIRMADA, Map.of("pedidoId", codigo, "estadoAnterior", anterior,
            "estadoNuevo", nuevo, "rol", Rol.ALMACEN));

Escriben línea las peticiones que cambian datos y las que tienen un evento, como un acceso denegado. La ruta sale sin los
códigos (`GET /pedidos/{id}`), para que no entre en el log texto escrito por quien llama (R4-06).

### 4. JSON con lo que trae Spring Boot
Formato `logstash` con los campos renombrados en `application.properties`, sin dependencias nuevas. `LOG_FORMATO=` (vacío)
lo cambia a texto para programar.

### 5. La versión se escribe una sola vez
Gradle pone la versión de `build.gradle` en `softworld.version` al construir. De ahí la leen la salud y los logs (R4-11).

## Consecuencias
- (+) `operacion` depende de `pedidos`, y nadie depende de `operacion`.
- (−) Al reiniciar o hacer un rollback se pierden los contadores. Los logs conservan los eventos.
- (−) Con varias instancias, cada una daría sus propios números.
