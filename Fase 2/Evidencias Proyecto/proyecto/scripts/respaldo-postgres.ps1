# Respaldo de la base PostgreSQL con pg_dump (formato comprimido .dump).
# Requiere las herramientas cliente de PostgreSQL (pg_dump) en el PATH.
#
# Uso:
#   $env:DATABASE_PASSWORD = 'contraseña-de-postgres'
#   .\scripts\respaldo-postgres.ps1
# Opcional: $env:PGHOST (localhost), $env:PGPORT (5432), $env:PGDATABASE (furgonapp), $env:DATABASE_USER (furgonapp)
# Restaurar en una base vacía:
#   pg_restore --no-owner -d furgonapp .tools/respaldos/<archivo>.dump
param([string]$Destino)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not (Get-Command pg_dump -ErrorAction SilentlyContinue)) { throw 'No se encontró pg_dump. Instala las herramientas cliente de PostgreSQL.' }
if (-not $env:DATABASE_PASSWORD) { throw 'Define $env:DATABASE_PASSWORD con la contraseña del usuario de PostgreSQL.' }
if (-not $Destino) { $Destino = Join-Path $projectRoot '.tools/respaldos' }
New-Item -ItemType Directory -Force -Path $Destino | Out-Null
$archivo = Join-Path $Destino ("furgonapp-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.dump')
$env:PGPASSWORD = $env:DATABASE_PASSWORD
try {
    $usuario = if ($env:DATABASE_USER) { $env:DATABASE_USER } else { 'furgonapp' }
    $servidor = if ($env:PGHOST) { $env:PGHOST } else { 'localhost' }
    $puerto = if ($env:PGPORT) { $env:PGPORT } else { '5432' }
    $base = if ($env:PGDATABASE) { $env:PGDATABASE } else { 'furgonapp' }
    & pg_dump -h $servidor -p $puerto -U $usuario -d $base -Fc -f $archivo
    if ($LASTEXITCODE -ne 0) { throw 'pg_dump falló; revisa la conexión y la contraseña.' }
} finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
Write-Host "Respaldo creado: $archivo"
