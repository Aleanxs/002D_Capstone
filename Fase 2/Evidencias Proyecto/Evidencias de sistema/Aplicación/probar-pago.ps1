# Arranca FurgonApp listo para probar un pago con Webpay (ambiente de pruebas de Transbank).
# Crea las cuentas de presentación y un contrato activo de $78.000 en una base de datos aparte.
& (Join-Path $PSScriptRoot 'start.ps1') -PagoPrueba @args
