# Publica FurgonApp en internet desde este PC, con HTTPS, usando un túnel gratuito de Cloudflare.
# Uso: .\publicar.ps1            (la primera vez compila; después arranca directo)
#      .\publicar.ps1 -Compilar  (vuelve a compilar, por ejemplo si cambiaste código)
# Mientras esta ventana esté abierta, la página está en internet. Enter = cerrar todo.
param([switch]$Compilar)
$ErrorActionPreference = 'Stop'
$projectRoot = $PSScriptRoot
$toolsDir = Join-Path $projectRoot '.tools'
$logsDir = Join-Path $toolsDir 'logs'
New-Item -ItemType Directory -Force -Path $toolsDir,$logsDir | Out-Null

foreach ($port in @(8080,3000)) {
    if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
        throw "El puerto $port está ocupado: FurgonApp ya está abierta. Ciérrala con .\detener.ps1 y vuelve a intentar."
    }
}

# 1. Programa del túnel (cloudflared, oficial de Cloudflare). Se descarga una sola vez.
$installed = Get-Command cloudflared -ErrorAction SilentlyContinue
if ($installed) { $cloudflared = $installed.Source } else {
    $cloudflared = Join-Path $toolsDir 'cloudflared.exe'
    if (-not (Test-Path -LiteralPath $cloudflared)) {
        Write-Host 'Descargando cloudflared de Cloudflare (solo la primera vez)...'
        $arch = if ($env:PROCESSOR_ARCHITECTURE -eq 'x86') { '386' } else { 'amd64' }
        $ProgressPreference = 'SilentlyContinue'
        Invoke-WebRequest -UseBasicParsing -OutFile $cloudflared `
            -Uri "https://github.com/cloudflare/cloudflared/releases/latest/download/cloudflared-windows-$arch.exe"
    }
}

# 2. Abrir el túnel y leer la dirección pública que entrega Cloudflare.
$tunnelLog = Join-Path $logsDir 'tunel.log'
Remove-Item -LiteralPath $tunnelLog -ErrorAction SilentlyContinue
Write-Host 'Abriendo la dirección pública...'
$tunnel = Start-Process -FilePath $cloudflared -PassThru -WindowStyle Hidden `
    -ArgumentList 'tunnel','--no-autoupdate','--url','http://127.0.0.1:3000' `
    -RedirectStandardError $tunnelLog -RedirectStandardOutput (Join-Path $logsDir 'tunel-salida.log')
$url = $null
for ($i = 0; $i -lt 90 -and -not $url; $i++) {
    Start-Sleep -Seconds 1
    if ($tunnel.HasExited) { break }
    try {
        $url = Get-Content -LiteralPath $tunnelLog -ErrorAction Stop |
            Select-String -Pattern 'https://[a-z0-9-]+\.trycloudflare\.com' -AllMatches |
            ForEach-Object { $_.Matches.Value } |
            Where-Object { $_ -ne 'https://api.trycloudflare.com' } |
            Select-Object -First 1
    } catch { }
}
if (-not $url) {
    if (-not $tunnel.HasExited) { Stop-Process -Id $tunnel.Id -Force }
    Write-Host ''
    Get-Content -LiteralPath $tunnelLog -Tail 15 -ErrorAction SilentlyContinue
    throw 'No se pudo abrir la dirección pública. Revisa que haya internet y vuelve a intentar. Si estás en la red de la universidad, prueba con otra red (por ejemplo, el celular compartiendo internet).'
}

# 3. Arrancar FurgonApp diciéndole su dirección pública (para Webpay y la seguridad del navegador).
$env:FRONTEND_URL = $url
$built = (Test-Path -LiteralPath (Join-Path $projectRoot 'backend/target/furgonapp-0.1.0.jar')) -and
         (Test-Path -LiteralPath (Join-Path $projectRoot 'frontend/.next/BUILD_ID'))
$skipBuild = $built -and -not $Compilar
try {
    # -PagoPrueba: cuentas, colegio, furgonista y un contrato de $78.000 listo para pagar (base aparte).
    & (Join-Path $projectRoot 'start.ps1') -PagoPrueba -SinNavegador -SkipBuild:$skipBuild
} catch {
    Stop-Process -Id $tunnel.Id -Force -ErrorAction SilentlyContinue
    throw
}
$processesFile = Join-Path $toolsDir 'processes.json'
$ids = Get-Content -LiteralPath $processesFile -Raw | ConvertFrom-Json
@{ backend = $ids.backend; frontend = $ids.frontend; tunel = $tunnel.Id } | ConvertTo-Json | Set-Content -LiteralPath $processesFile
Set-Content -LiteralPath (Join-Path $toolsDir 'direccion-publica.txt') -Value $url

# 4. Esperar a que todo responda, también desde internet.
Write-Host 'Esperando que FurgonApp termine de iniciar (puede tardar 1 minuto)...'
$ready = $false
for ($i = 0; $i -lt 90 -and -not $ready; $i++) {
    try {
        Invoke-RestMethod -Uri "$url/api/health" -TimeoutSec 5 | Out-Null
        Invoke-WebRequest -UseBasicParsing -Uri "$url/" -TimeoutSec 10 | Out-Null
        $ready = $true
    } catch { Start-Sleep -Seconds 2 }
}
if (-not $ready) {
    Write-Host 'Todavía no responde desde internet. Espera un minuto y abre la dirección igual; si sigue sin cargar, revisa .tools\logs.' -ForegroundColor Yellow
}

try { Set-Clipboard -Value $url } catch { }
Write-Host ''
Write-Host '==============================================================' -ForegroundColor Green
Write-Host ' FurgonApp está en internet:' -ForegroundColor Green
Write-Host "   $url" -ForegroundColor Green
Write-Host ' (ya quedó copiada; se puede abrir desde cualquier celular o PC)' -ForegroundColor Green
Write-Host '==============================================================' -ForegroundColor Green
Write-Host 'Cuentas (contraseña 123): admin@test.com, apoderado@test.com, furgonista@test.com, colegio@test.com'
Write-Host 'Pago listo: apoderado@test.com → Mis contratos → Pagar (contrato de $78.000 con Carlos Prueba).'
Write-Host 'Tarjeta Webpay de prueba: 4051 8856 0044 6623 · CVV 123 · RUT 11.111.111-1 · clave 123'
Write-Host ''
Write-Host 'No cierres esta ventana ni apagues el PC mientras presentan.' -ForegroundColor Yellow
Start-Process $url

# 5. Mantener el PC despierto mientras esté publicada, y cerrar todo al presionar Enter.
if (-not ('FurgonApp.Energia' -as [type])) {
    Add-Type -Namespace FurgonApp -Name Energia -MemberDefinition '[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint esFlags);'
}
[FurgonApp.Energia]::SetThreadExecutionState([uint32]2147483651) | Out-Null
try {
    Read-Host 'Presiona Enter para cerrar FurgonApp y quitarla de internet'
} finally {
    [FurgonApp.Energia]::SetThreadExecutionState([uint32]2147483648) | Out-Null
    & (Join-Path $projectRoot 'detener.ps1')
}
