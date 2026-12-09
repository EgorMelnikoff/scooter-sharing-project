param(
    [string]$GatewayUrl='http://localhost:8088',
    [Microsoft.PowerShell.Commands.WebRequestSession]$Session
)
$ErrorActionPreference='Stop'
if (-not $Session) { $Session = & "$PSScriptRoot/open-course-session.ps1" -GatewayUrl $GatewayUrl }
$csrf = Invoke-RestMethod -WebSession $Session "$GatewayUrl/bff/csrf"
try {
    $headers = @{$csrf.headerName=$csrf.token}
    $parkingZone = Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/parking_zones" `
        -ContentType 'application/json' -Headers $headers -Body '{"name":"Outbox Demo Parking Zone"}'
    $body = @{modelName='Outbox Demo Scooter';serialNumber=('978'+(Get-Random -Minimum 1000000000L -Maximum 9999999999L));
        parkingZoneId=$parkingZone.id;batteryLevel=95;latitude=55.7512;longitude=37.6184} | ConvertTo-Json
    $scooter = Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/scooters" `
        -ContentType 'application/json' -Headers $headers -Body $body
    $ride = Invoke-RestMethod -WebSession $Session -Method Post -Uri "$GatewayUrl/api/rides" `
        -ContentType 'application/json' -Headers $headers -Body (@{scooterId=$scooter.id} | ConvertTo-Json)
    $scooter | Add-Member -NotePropertyName rideId -NotePropertyValue $ride.id
    return $scooter
} finally {
    $null = $Session.Headers.Remove($csrf.headerName)
}
