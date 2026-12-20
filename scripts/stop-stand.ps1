[CmdletBinding()]
param(
    [switch]$RemoveVolumes
)
$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $PSScriptRoot
$env:PROJECT_ROOT = ($projectRoot -replace '\\', '/')

$jenkinsCompose = Join-Path $projectRoot 'compose.jenkins.yaml'
$appCompose = Join-Path $projectRoot 'compose.yaml'

Write-Host 'Останавливаю стенд и Jenkins...' -ForegroundColor Cyan
if ($RemoveVolumes) {
    & docker compose -f $appCompose down -v
    & docker compose -f $jenkinsCompose down -v
    Write-Host 'Контейнеры и тома удалены. При следующем запуске потребуется повторное скачивание зависимостей.' -ForegroundColor Yellow
} else {
    & docker compose -f $appCompose down
    & docker compose -f $jenkinsCompose down
    Write-Host 'Контейнеры остановлены. Тома (БД, кэш Maven, настройки Jenkins) сохранены.' -ForegroundColor Green
}
