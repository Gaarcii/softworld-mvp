# Cómo trabajamos en este repo

Resumen de lo decidido en el plan de UT3 (§5 y §6), adaptado a un equipo de 3.

## 1. Tareas (backlog)

- Cada tarea es un **Issue de GitHub** con su ID en el título: `REQ-03: pedido idempotente por id_origen`.
- IDs válidos: `REQ-xx` / `R4-xx` (requisitos), `INC-xx` (incidencias del caso), `SETUP-xx` (configuración), `DOC-xx` (documentación).
- Antes de empezar una tarea (Definition of Ready): está claro qué se pide y cómo se comprueba, y no depende de algo sin hacer.
- Asígnate el issue antes de empezar para que no lo coja otro.

## 2. Ramas

- `main` siempre funciona. **Nadie hace push directo a `main`.**
- Una rama corta por tarea, creada desde `main` actualizado:

| Tipo | Formato | Ejemplo |
|---|---|---|
| Funcionalidad | `feat/<ID>-<descripcion>` | `feat/REQ-03-idempotencia` |
| Corrección | `fix/<ID>-<descripcion>` | `fix/INC-01-duplicado-reconexion` |
| Documentación | `docs/<ID>-<descripcion>` | `docs/DOC-01-adr-002-pwa` |
| Configuración | `chore/<ID>-<descripcion>` | `chore/SETUP-02-docker-postgres` |
| Urgencia | `hotfix/<ID>-<descripcion>` | `hotfix/INC-05-login-roto` |

- "Corta" quiere decir que se fusiona en 1-3 días. Si crece, se divide en otra tarea.

```bash
git switch main
git pull
git switch -c feat/REQ-03-idempotencia
```

## 3. Commits

- Formato: `<ID>: <qué hace, en presente>`
  - ✅ `REQ-03: rechaza pedido con id_origen duplicado`
  - ❌ `cambios`, `arreglo`, `wip`
- Commits pequeños y frecuentes. Nada de binarios, `.env`, `node_modules` ni `build/`.

## 4. Pull request

1. Antes de abrirlo, actualiza tu rama con `main` y comprueba que todo pasa:
   ```bash
   git fetch origin
   git rebase origin/main
   cd backend && ./gradlew build      # si tocaste backend
   cd frontend && npm test            # si tocaste frontend
   ```
2. Abre el PR contra `main` y rellena la plantilla. Título = ID + descripción.
3. Revisión:
   - **Riesgo alto** (pedidos, reservas, seguridad, migraciones de BD): revisa alguien distinto del autor antes de fusionar.
   - **Resto** (documentación, configuración, estilos): el autor puede fusionar su propio PR.
4. El revisor comprueba: ¿hace lo que dice el issue?, ¿tiene pruebas del caso normal **y** de la excepción?, ¿hay secretos o datos reales?
5. Fusión con **Squash and merge** (un commit por tarea en `main`). Después se borra la rama.

## 5. Definition of Done

Una tarea está terminada cuando:
- [ ] El PR está aprobado y fusionado.
- [ ] Las pruebas pertinentes pasan (no solo el caso feliz).
- [ ] No hay secretos ni datos reales en el código.
- [ ] La documentación afectada está actualizada (README, ADR, contrato de API).
- [ ] El issue está cerrado y enlazado al PR.

Si un cambio es de riesgo alto, además: prueba de integración y revisión por otro miembro del equipo.

## 6. Decisiones

- Toda decisión de arquitectura o tecnología va en `docs/adr/NNN-titulo.md` (contexto, alternativas, decisión, consecuencias).
- Si lo hemos decidido por WhatsApp o en una llamada, no está decidido hasta que esté en un ADR.

## 7. Versiones

- Versionado semántico con etiquetas: `v0.1.0`, `v0.2.0`…
- Mientras no esté aceptado el piloto: `v0.x.y`. Para la demo de UT5 se etiqueta la versión exacta que se va a enseñar.

```bash
git tag -a v0.1.0 -m "Primer vertical slice: POST /pedidos idempotente"
git push origin v0.1.0
```

## 8. Uso de IA

Se permite usar asistentes de IA (por ejemplo, Claude Code) con las condiciones de nuestro plan de UT3 (§11.2):
el código generado se revisa en el PR como cualquier otro, con pruebas, y quien lo sube responde de él.
El contexto que usa Claude Code está en `CLAUDE.md` y `docs/contexto-caso.md`.

## 9. Chuleta de Git

### El ciclo completo de una tarea

```bash
# 1. Partir de main actualizado
git switch main
git pull

# 2. Crear la rama y cambiarse a ella
git switch -c feat/REQ-03-idempotencia

# 3. Trabajar y hacer commits
git add .
git commit -m "REQ-03: rechaza pedido con id_origen duplicado"

# 4. Primera subida de la rama (el -u la enlaza con GitHub)
git push -u origin feat/REQ-03-idempotencia
#    Las siguientes veces basta con:
git push

# 5. Abrir el PR en GitHub → revisión → Squash and merge

# 6. Volver a main y borrar la rama local
git switch main
git pull
git branch -D feat/REQ-03-idempotencia
git fetch --prune
```

> **¿Por qué `-D` y no `-d`?** Con *Squash and merge*, GitHub junta tus commits en uno nuevo dentro de `main`.
> Git no reconoce tus commits originales en `main`, así que `-d` se queja de que la rama "no está fusionada".
> Si el PR ya está fusionado en GitHub, `-D` es seguro.

### Ver ramas

```bash
git branch            # ramas locales (la actual con *)
git branch -a         # locales + remotas
git branch -vv        # con su rama remota y si va por delante o por detrás
```

### Traer los últimos cambios de main a tu rama

Hazlo antes de abrir el PR, o si `main` ha cambiado mientras trabajabas:

```bash
git fetch origin
git rebase origin/main
# si ya habías subido la rama, hay que forzar la subida (de forma segura):
git push --force-with-lease
```

Si el rebase da **conflictos**:
```bash
# 1. Abre los archivos marcados, resuelve el conflicto y guarda
git add <archivo>
git rebase --continue
# Si te lías y quieres volver a como estabas antes del rebase:
git rebase --abort
```

> Usa siempre `--force-with-lease`, nunca `--force` a secas: si un compañero ha subido algo a tu rama, el primero se niega en vez de machacarlo.

### Limpiar todas las ramas locales ya fusionadas

Borra las ramas locales cuya rama remota ya no existe (porque GitHub la borró al fusionar):

```bash
# WSL / Linux / Mac
git switch main
git fetch --prune
git branch -vv | grep ': gone]' | awk '{print $1}' | xargs -r git branch -D
```

```powershell
# PowerShell (Windows)
git switch main
git fetch --prune
git branch -vv | Select-String ': gone]' | ForEach-Object { ($_ -split '\s+')[1] } | ForEach-Object { git branch -D $_ }
```

### Borrar una rama remota a mano

Solo si GitHub no la borró sola:

```bash
git push origin --delete feat/REQ-03-idempotencia
```

### Apaños frecuentes

```bash
# Me he equivocado de rama y aún no he hecho commit → me llevo los cambios a otra
git stash
git switch -c fix/INC-01-lo-correcto
git stash pop

# Deshacer el último commit SIN perder los cambios (solo si NO lo has subido)
git reset --soft HEAD~1

# Corregir el mensaje del último commit (solo si NO lo has subido)
git commit --amend -m "REQ-03: mensaje corregido"

# Renombrar la rama en la que estoy
git branch -m feat/REQ-03-nombre-nuevo

# Descartar los cambios de un archivo (¡se pierden!)
git restore <archivo>
```

### Reglas de oro

- Nunca trabajes directamente en `main`. Si te das cuenta de que lo estás haciendo, `git stash` y crea una rama.
- Nunca reescribas (`reset`, `amend`, `rebase`) commits que **otro** ya tiene. En tu propia rama, antes del PR, no pasa nada.
- Ante la duda, `git status`: casi siempre te dice qué hacer a continuación.