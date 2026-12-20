[CmdletBinding()]
param(
    [int]$TimeoutSeconds = 180
)
$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$composeFile = Join-Path $projectRoot 'compose.jenkins.yaml'

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    throw 'Docker CLI не найден. Установите Docker Desktop.'
}

& docker info > $null
if ($LASTEXITCODE -ne 0) {
    throw 'Docker daemon недоступен. Запустите Docker Desktop (режим Linux containers) и повторите команду.'
}

$env:PROJECT_ROOT = ($projectRoot -replace '\\', '/')

Write-Host "Сборка и запуск Jenkins (проект: $env:PROJECT_ROOT)..." -ForegroundColor Cyan
& docker compose -f $composeFile up -d --build
if ($LASTEXITCODE -ne 0) {
    throw 'Не удалось запустить Jenkins. Проверьте вывод docker compose.'
}

$deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
$ready = $false
while ([DateTime]::UtcNow -lt $deadline) {
    try {
        $response = Invoke-WebRequest -Uri 'http://localhost:8090/login' -UseBasicParsing -TimeoutSec 3
        if ($response.StatusCode -eq 200) { $ready = $true; break }
    } catch {
        Start-Sleep -Seconds 2
    }
}

Write-Host ''
if ($ready) {
    Write-Host 'Jenkins готов:  http://localhost:8090' -ForegroundColor Green
} else {
    Write-Host 'Jenkins ещё инициализируется (первая сборка образа/плагинов может занять время).' -ForegroundColor Yellow
}
Write-Host 'Логин / пароль: admin / admin-dev-only'
Write-Host 'Задача:         scooter-sharing-pipeline (сборка запускается автоматически при старте Jenkins)'
Write-Host 'Приложение:     http://localhost:8088'
Write-Host 'Grafana:        http://localhost:3000 (admin / admin-dev-only)'
Write-Host 'Логи Jenkins:   docker compose -f compose.jenkins.yaml logs -f jenkins'
