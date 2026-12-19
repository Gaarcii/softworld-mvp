# ADR-006: Acceso con JWT y roles

- Estado: Aceptada
- Fecha: 2026-12-19
- Requisitos relacionados: REQ-06, R4-03, R4-06, R4-10, INC-04
- Relacionado: `docs/api/contrato-api.md` (§4, §7.2, §8, S-34, S-35), ADR-001, ADR-005 (S-40)

## Contexto
El contrato fija el comportamiento: cuentas nominativas, `POST /auth/login` con un JWT de 30 minutos, cinco roles, 401 y
403 con el formato común de errores y un límite de 5 accesos fallidos por cuenta en 15 minutos. No dice cómo se firma el
token, cómo se guarda la contraseña, dónde se cuentan los fallos ni qué pasa si se desactiva a alguien que ya ha entrado.

## Decisiones

### 1. Token: soporte de Spring Security y firma HS256
El backend emite y comprueba los JWT con el módulo *resource server* de Spring Security, sin filtro propio.

- **Firma HS256**, con una única clave: el mismo backend firma y comprueba (ADR-001).
- **Clave** en la variable de entorno `JWT_CLAVE`: al menos 32 bytes aleatorios en Base64. Si falta o es corta, el backend
  no arranca (R4-10). Los tests generan una al azar en cada ejecución.
- **Contenido:** `sub` (código del usuario, `USR-003`), `roles`, `iat` y `exp`. No lleva el nombre ni otros datos personales,
  porque el contenido de un JWT va firmado, pero no cifrado.
- **Caducidad exacta de 30 minutos** (S-34). Spring añade por defecto 60 segundos de margen por si los relojes de dos
  máquinas no coinciden; aquí se quita, porque solo hay una.

Alternativas descartadas: la librería `jjwt` con un filtro propio (obliga a escribir y mantener la validación) y RS256
(tiene sentido cuando otro servicio comprueba los tokens sin poder emitirlos).

### 2. Contraseñas: BCrypt
`usuario.contrasena_hash` guarda un hash BCrypt con coste 10. BCrypt solo usa los primeros 72 bytes, así que el login no
admite contraseñas más largas.

Alternativa descartada: Argon2. Es más resistente, pero necesita otra dependencia.

**Para el script de datos sintéticos:** las contraseñas se guardan ya convertidas con BCrypt (empiezan por `$2a$10$`
o `$2b$10$`), nunca en claro.

### 3. Límite de accesos fallidos: en memoria
Se cuentan por nombre de usuario en la memoria del backend. Al quinto fallo en 15 minutos, los siguientes intentos
responden `429` con `Retry-After`, aunque la contraseña sea correcta. Un acceso correcto pone el contador a cero.

- También cuenta para usuarios que no existen. Si no, recibir o no un `429` revelaría qué cuentas existen.
- El contador se pierde al reiniciar y no se comparte entre instancias. Vale mientras haya una sola (ADR-001, R4-03).
- Riesgo aceptado: alguien que conozca un nombre de usuario puede bloquearle el acceso 15 minutos a propósito.

Alternativa descartada: una tabla en PostgreSQL. Sobrevive a un reinicio, pero añade una migración y una escritura por intento.

El límite de 120 peticiones por minuto (contrato §4.4) se hace en otra tarea.

### 4. Usuario desactivado con un token vigente
Desactivar una cuenta impide volver a entrar, pero el token ya emitido sigue valiendo hasta que caduca: 30 minutos como
máximo. Lo mismo pasa al quitar un rol.

**Riesgo aceptado** para el MVP. Para un corte inmediato de todos los usuarios, se cambia `JWT_CLAVE` y se reinicia.

Alternativa descartada: consultar el usuario en la base de datos en cada petición.

### 5. Permisos: todo cerrado por defecto y el rol junto a cada operación
- Todas las rutas exigen un token, salvo `POST /auth/login` y `GET /salud`.
- El rol se declara en el controlador con `@PreAuthorize("hasRole('ALMACEN')")`, según la matriz del contrato (§4.3).
  Así cada módulo es dueño de sus permisos (ADR-001) y se ven junto a la operación.

Alternativa descartada: una lista central de rutas y roles. Obliga a tocar el mismo fichero en cada historia, y una ruta
mal escrita deja la operación sin su control.

## Consecuencias
- (+) Sin sesiones en el servidor: un reinicio no expulsa a nadie mientras la clave no cambie.
- (+) Una operación nueva nace cerrada: si se olvida el rol, al menos exige un token.
- (−) Si se olvida `@PreAuthorize`, la operación queda abierta a cualquier rol. Cada operación necesita su prueba de `403`.
- (−) No se puede invalidar un token concreto antes de que caduque.
