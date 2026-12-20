# Запуск на зачёте (Windows, PowerShell, без скриптов)

## Что должно быть установлено

- Docker Desktop, запущен и в режиме Linux containers
- Проект лежит в папке, например `C:\scooter-sharing-project`
- Интернет (только для первого запуска — качаются образы и зависимости)


**1. Открыть PowerShell в папке проекта**

```powershell
cd C:\scooter-sharing-project
```

**2. Указать путь к проекту (один раз на сессию PowerShell)**

```powershell
$env:PROJECT_ROOT = (Get-Location).Path -replace '\\', '/'
```

**3. Собрать образ Jenkins и запустить его**

```powershell
docker compose -f compose.jenkins.yaml up -d --build
```

Первая сборка образа занимает 5–10 минут. Повторные запуски — быстро, без `--build`.

**4. Открыть Jenkins**

В браузере: `http://localhost:8090`

- Логин: `admin`
- Пароль: `admin-dev-only`

Задача `scooter-sharing-pipeline` уже создана, и сборка **запускается сама** — веб-хуки не используются. Ждать зелёный статус в Jenkins (клик по номеру сборки → Console Output). Первая сборка 15–30 минут, повторные — заметно быстрее.

**5. Проверить результат**

- Приложение: `http://localhost:8088` → войти `fleet_manager / fleet_manager`
- Grafana: `http://localhost:3000` → `admin / admin-dev-only`

## Проверка требования «пересобирает при перезапуске»

```powershell
docker restart enterprise-scooters-jenkins
```

Через минуту-две в Jenkins сама встанет в очередь новая сборка — pipeline заново соберёт и поднимет весь стенд.

Ручной запуск сборки: Jenkins → `scooter-sharing-pipeline` → **Build Now**.

Смотреть лог контейнера:

```powershell
docker compose -f compose.jenkins.yaml logs -f jenkins
```

## Остановка

```powershell
docker compose -f compose.yaml down
docker compose -f compose.jenkins.yaml down
```

Тома (БД, кэш Maven, настройки Jenkins) сохраняются. Добавить `-v` к обеим командам — если нужно всё удалить.

## Если стенд поднимается внутри VirtualBox VM с Linux

Внутри VM — те же шаги, но в терминале Linux:

```bash
cd scooter-sharing-project
export PROJECT_ROOT="$(pwd)"
docker compose -f compose.jenkins.yaml up -d --build
```

Чтобы из Windows попасть в Jenkins внутри VM (VM в режиме NAT): VirtualBox → Настройки → Сеть → Дополнительно → Проброс портов — добавить правила `8090 → 8090`, `8088 → 8088`, `3000 → 3000`. После этого `http://localhost:8090` из Windows откроет Jenkins из VM.
