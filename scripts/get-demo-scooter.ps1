param(
    [Parameter(Mandatory)][Microsoft.PowerShell.Commands.WebRequestSession]$Session,
    [string]$GatewayUrl = 'http://localhost:8088'
)
$ErrorActionPreference = 'Stop'
$scooters = Invoke-RestMethod -WebSession $Session -Uri "$GatewayUrl/api/scooters"
if ($scooters.Count -gt 0) { return $scooters[0] }
$csrf = Invoke-RestMethod -WebSession $Session -Uri "$GatewayUrl/bff/csrf"
try {
    $headers = @{$csrf.headerName=$csrf.token}
    $parkingZone = Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/parking_zones" `
        -ContentType 'application/json' -Headers $headers -Body '{"name":"Retry Demo Parking Zone"}'
    $body = @{modelName='Retry Demo Scooter';serialNumber=('978'+(Get-Random -Minimum 1000000000L -Maximum 9999999999L));
        parkingZoneId=$parkingZone.id;batteryLevel=95;latitude=55.7512;longitude=37.6184} | ConvertTo-Json
    Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/scooters" `
        -ContentType 'application/json' -Headers $headers -Body $body
} finally {
    $null = $Session.Headers.Remove($csrf.headerName)
}
