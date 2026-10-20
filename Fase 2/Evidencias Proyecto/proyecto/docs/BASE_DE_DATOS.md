# Base de datos

FurgonApp usa **PostgreSQL** como base de datos para el servidor y **H2** para trabajar en local sin instalar nada. Las dos usan el mismo esquema, creado por las migraciones Flyway de `backend/src/main/resources/db/migration`.

| Dónde | Motor | Cómo se arranca |
|---|---|---|
| Tu PC, sin instalar nada | H2 (archivo `backend/data/furgonapp-accounts.mv.db`) | `.\start.ps1` |
| Tu PC, con PostgreSQL instalado | PostgreSQL | `.\start.ps1 -Postgres` |
| Servidor (hosting) | PostgreSQL | perfil `production` con variables de entorno |

## Esquema

12 tablas: `app_user`, `driver_profile`, `vehicle`, `coverage_area`, `institution`, `driver_institution`, `guardian_institution`, `driver_document`, `media_asset`, `quote`, `transport_contract` y `notification`. Todas usan UUID como clave primaria y `created_at`/`updated_at`.

| Migración | Contenido |
|---|---|
| V1 | Tablas, claves foráneas, restricciones `CHECK` y primeros índices |
| V2 | Correo normalizado (minúsculas, sin espacios) |
| V3 | Índices para las claves foráneas que no tenían uno |

Hibernate solo valida el esquema (`ddl-auto: validate`); nunca crea ni borra tablas. Para cambiar el esquema se agrega una migración nueva (`V4__descripcion.sql`); nunca se edita una ya aplicada.

## Usar PostgreSQL en tu PC (opcional)

1. Instala PostgreSQL 16 o 17 para Windows (incluye pgAdmin y `pg_dump`).
2. En pgAdmin o `psql`, crea el usuario y la base:
   ```sql
   CREATE USER furgonapp PASSWORD 'elige-una-contraseña';
   CREATE DATABASE furgonapp OWNER furgonapp;
   ```
3. En PowerShell, desde la carpeta `proyecto`:
   ```powershell
   $env:DATABASE_PASSWORD = 'elige-una-contraseña'
   .\start.ps1 -Postgres
   ```
   Flyway crea las tablas en el primer arranque. Si la base está vacía, se crean las cuatro cuentas iniciales de `.tools/CUENTAS-INICIALES.md`.

### Pasar tus datos de H2 a PostgreSQL

Si ya tienes cuentas y datos en H2 y quieres conservarlos, haz esto **antes** del paso 3 (con la aplicación detenida y la base PostgreSQL vacía):

```powershell
$env:DATABASE_PASSWORD = 'elige-una-contraseña'
.\scripts\migrar-h2-a-postgres.ps1
.\start.ps1 -SkipBuild -Postgres
```

El script abre H2 en solo lectura, crea el esquema en PostgreSQL, copia las 12 tablas en una sola transacción y compara el número de filas. Si PostgreSQL ya tiene datos, no copia nada. Las contraseñas siguen funcionando porque se copian sus hash BCrypt.

## Respaldos

- **PostgreSQL:** `.\scripts\respaldo-postgres.ps1` crea `.tools/respaldos/furgonapp-AAAAMMDD-HHMMSS.dump`. Para restaurar en una base vacía: `pg_restore --no-owner -d furgonapp archivo.dump`.
- **H2:** con la aplicación detenida, copia `backend/data/furgonapp-accounts.mv.db`.

Guarda también `.tools/local.properties`: contiene el secreto JWT y las contraseñas iniciales.

## En el servidor

Casi todos los proveedores (Render, Railway, Neon, Supabase, un VPS, etc.) entregan una base PostgreSQL con host, puerto, nombre, usuario y contraseña. Configura estas variables de entorno en el backend:

| Variable | Ejemplo | Obligatoria |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `production` | Sí |
| `DATABASE_URL` | `jdbc:postgresql://HOST:5432/BASE?sslmode=require` | Sí |
| `DATABASE_USER` | usuario del proveedor | Sí |
| `DATABASE_PASSWORD` | contraseña del proveedor | Sí |
| `JWT_SECRET` | 32 caracteres aleatorios o más | Sí |
| `FRONTEND_URL` | `https://tu-dominio` (CORS) | Sí |
| `DATABASE_POOL_SIZE` | `5` (los planes gratuitos limitan conexiones) | No |
| `PORT` | lo define el proveedor | No |

Importante: `DATABASE_URL` debe empezar con `jdbc:postgresql://`. Si el proveedor entrega una URL tipo `postgres://usuario:clave@host:5432/base`, pásala a `jdbc:postgresql://host:5432/base?sslmode=require` y pon usuario y contraseña en sus propias variables.

El perfil `production` no tiene valores por defecto para la base: si falta una variable, el backend no arranca (así no se conecta por error a una base equivocada). También bloquea `flyway clean`, que borraría el esquema.

**Primer arranque en una base vacía:** para crear las cuentas iniciales define `BOOTSTRAP_ENABLED=true` y `APP_BOOTSTRAP_ADMIN_PASSWORD`, `APP_BOOTSTRAP_APODERADO_PASSWORD`, `APP_BOOTSTRAP_FURGONISTA_PASSWORD` y `APP_BOOTSTRAP_COLEGIO_PASSWORD`. Después del primer arranque, vuelve a poner `BOOTSTRAP_ENABLED=false`. Para llevar tus datos locales al servidor, ejecuta `migrar-h2-a-postgres.ps1` con `DATABASE_URL`, `DATABASE_USER` y `DATABASE_PASSWORD` apuntando a la base del proveedor, en lugar de usar bootstrap.

## Archivos subidos

Los documentos de furgonistas, fotos y logos se guardan dentro de la base (columnas `bytea`, máximo 5 MB cada uno). Es simple y se respalda junto con todo lo demás. Con muchos usuarios conviene moverlos a un almacenamiento de archivos (por ejemplo S3), porque hacen crecer la base y los respaldos.
