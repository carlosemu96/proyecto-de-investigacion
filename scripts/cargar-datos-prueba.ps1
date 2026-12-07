# Carga (o regenera) los datos de prueba DEMO- del sistema Grupo NE.
# Uso:  powershell -ExecutionPolicy Bypass -File scripts\cargar-datos-prueba.ps1
#       powershell -ExecutionPolicy Bypass -File scripts\cargar-datos-prueba.ps1 -Eliminar
param([switch]$Eliminar)

$ErrorActionPreference = "Stop"
$api = "http://localhost:8080/api/v1/demo-data"

Write-Host "Obteniendo token de Keycloak (usuario admin)..."
$token = (Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8081/realms/grupone/protocol/openid-connect/token" `
  -ContentType "application/x-www-form-urlencoded" `
  -Body @{ client_id = "maintenance-web"; grant_type = "password"; username = "admin"; password = "admin123" }).access_token
$headers = @{ Authorization = "Bearer $token" }

if ($Eliminar) {
  Write-Host "Eliminando datos de prueba..."
  Invoke-RestMethod -Method Delete -Uri $api -Headers $headers | Format-List
} else {
  Write-Host "Generando datos de prueba (puede tardar unos segundos)..."
  Invoke-RestMethod -Method Post -Uri $api -Headers $headers -TimeoutSec 300 | Format-List
}

Write-Host "Estado actual:"
$estado = Invoke-RestMethod -Uri $api -Headers $headers
Write-Host ("Cargados: {0} | Vehiculos: {1} | Repuestos: {2}" -f $estado.loaded, $estado.vehicles, $estado.parts)
