# Cierra FurgonApp (backend, frontend y, si está publicada, el túnel a internet).
$ErrorActionPreference = 'Stop'
$processesFile = Join-Path $PSScriptRoot '.tools/processes.json'
$expected = @{ backend = 'java'; frontend = 'node'; tunel = 'cloudflared' }
$stopped = 0
if (Test-Path -LiteralPath $processesFile) {
    $ids = Get-Content -LiteralPath $processesFile -Raw | ConvertFrom-Json
    foreach ($part in $expected.Keys) {
        $id = $ids.$part
        if (-not $id) { continue }
        $process = Get-Process -Id $id -ErrorAction SilentlyContinue
        # Solo se cierra si sigue siendo el mismo programa (Windows reutiliza los números de proceso).
        if ($process -and $process.ProcessName -like "$($expected[$part])*") {
            Stop-Process -Id $id -Force
            $stopped++
        }
    }
    Remove-Item -LiteralPath $processesFile -Force
}
if ($stopped -gt 0) { Write-Host "FurgonApp cerrada ($stopped procesos)." -ForegroundColor Green }
else { Write-Host 'FurgonApp no estaba abierta.' }
