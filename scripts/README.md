# Datos sintéticos

`datos-sinteticos.sql` llena la base de datos con el volumen que da el cliente (UT4, §7): 12 usuarios, 60 clientes,
120 productos, 180 pedidos y 240 líneas. Todo es inventado y sale siempre igual, así que los tres vemos los mismos datos (R4-09).

## Cargar los datos

Antes: `docker compose up -d` y haber arrancado el backend al menos una vez, porque es quien crea las tablas (Flyway).

Desde la raíz del repo (los mismos comandos en PowerShell y en WSL):

```bash
docker compose cp scripts/datos-sinteticos.sql postgres:datos-sinteticos.sql
docker compose exec postgres sh -c 'psql -q -U $POSTGRES_USER -d $POSTGRES_DB -v contrasena=elige-una -f datos-sinteticos.sql'
```

Cambia `elige-una` por la contraseña que quieras (mínimo 8 caracteres, sin espacios). Será la de todas las cuentas de
prueba en tu máquina. No está en el repo a propósito (R4-10).

### Volver al estado inicial

Si ya hay datos, el script se niega a tocarlos. Para **borrarlo todo** y empezar de cero, añade `-v reiniciar=si`:

```bash
docker compose exec postgres sh -c 'psql -q -U $POSTGRES_USER -d $POSTGRES_DB -v contrasena=elige-una -v reiniciar=si -f datos-sinteticos.sql'
```

Si el script ha cambiado, repite antes el `docker compose cp`. Si ya habías entrado en la aplicación, vuelve a entrar.

## Usuarios

| Usuario | Rol |
|---|---|
| `comercial01` a `comercial05` | `COMERCIAL` |
| `almacen01` a `almacen03` | `ALMACEN` |
| `administracion01` | `ADMINISTRACION` |
| `soporte01` | `SOPORTE` |
| `operacion01` | `OPERACION` |
| `comercial06` | `COMERCIAL`, dado de baja: no puede entrar |

## Casos preparados

| Caso | Datos |
|---|---|
| Cliente y producto de los ejemplos del contrato | `CLI-0007`, `PRD-0042` |
| Dos clientes con el mismo nombre | `CLI-0007` y `CLI-0060` |
| Cliente inactivo (`CLIENTE_NO_VALIDO`) | `CLI-0013`, `CLI-0026`, `CLI-0039`, `CLI-0052` |
| Producto inactivo (`PRODUCTO_NO_VALIDO`) | `PRD-0100`, `PRD-0110`, `PRD-0120` |
| Stock insuficiente | `PRD-0060` y `PRD-0070` (agotados) |
| Conflicto: dos pedidos por la última unidad | `PRD-0041` (queda 1) |
| Ejemplo del contrato §7.5: el primer pedido cabe y el segundo ya no | `PRD-0051` (quedan 2) |
| Bandeja del almacén (HU-02) | `PED-0157` a `PED-0180`, pendientes |
| Pedido de DEF-DAM-01 | `PED-0180`, pendiente, de `comercial03` |
| Pedido repetido (PC-02): reenviar el mismo `idOrigen` | El de `PED-0180` es `00000000-0000-4000-8000-000000000180`; los demás, igual con su número |
| Registrado sin conexión y recibido 95 minutos después | `PED-0005`, `PED-0025`, `PED-0045`… (uno de cada 20) |

Las fechas son fijas (del 3/11 al 22/12/2026), así que los pedidos pendientes siempre llevan más de 30 minutos esperando.

## Pendiente

Las 35 incidencias del cliente no se cargan: no tienen tabla en la v1. Van con los datos del prototipo de HU-04 (ADR-005).

Si una migración cambia estas tablas, revisa el script en el mismo cambio.
