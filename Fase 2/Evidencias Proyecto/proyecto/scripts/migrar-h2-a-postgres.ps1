# Copia las cuentas y datos de la base local H2 a una base PostgreSQL vacía.
# La base H2 se abre en solo lectura: no se borra ni se modifica.
#
# Uso (con la aplicación detenida):
#   $env:DATABASE_PASSWORD = 'contraseña-de-postgres'
#   .\scripts\migrar-h2-a-postgres.ps1
# Opcional: $env:DATABASE_URL (por defecto jdbc:postgresql://localhost:5432/furgonapp)
#           $env:DATABASE_USER (por defecto furgonapp)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$backendDir = Join-Path $projectRoot 'backend'
$jar = Join-Path $backendDir 'target/furgonapp-0.1.0.jar'
if (-not (Test-Path -LiteralPath $jar)) { throw 'No existe backend/target/furgonapp-0.1.0.jar. Ejecuta primero .\start.ps1 para compilar.' }
if (-not (Test-Path -LiteralPath (Join-Path $backendDir 'data/furgonapp-accounts.mv.db'))) { throw 'No se encontró la base H2 en backend/data/furgonapp-accounts.mv.db.' }
if (-not $env:DATABASE_PASSWORD) { throw 'Define $env:DATABASE_PASSWORD con la contraseña del usuario de PostgreSQL.' }
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) { throw 'El backend está en ejecución (puerto 8080). Detenlo antes de copiar: la base H2 no puede estar abierta.' }
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Push-Location $backendDir
try {
    & java '-Dstdout.encoding=UTF-8' '-Dsun.stdout.encoding=UTF-8' '-Dsun.stderr.encoding=UTF-8' '-Dloader.main=cl.furgonapp.tools.H2ToPostgres' -cp $jar org.springframework.boot.loader.launch.PropertiesLauncher
    if ($LASTEXITCODE -ne 0) { throw 'La copia no se completó. PostgreSQL quedó sin cambios en los datos.' }
} finally { Pop-Location }
Write-Host 'Listo. Arranca la aplicación con .\start.ps1 -Postgres'
