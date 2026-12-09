# Scooter Sharing Platform — учебный микросервисный проект

Проект адаптирован из исходного учебного стенда с сохранением его инфраструктурных сценариев: PostgreSQL/Flyway, серверные сессии и CSRF, OAuth 2.0/OIDC/JWT, Gateway/BFF, корреляция запросов, OpenTelemetry, Prometheus/Grafana/Loki/Tempo, тайм-ауты, Retry/Circuit Breaker/Bulkhead/RateLimiter, RabbitMQ и Transactional Outbox/Inbox.

## Предметная область

Система моделирует шеринг электросамокатов:

- `Scooter` — самокат, серийный номер, модель, заряд аккумулятора, координаты и состояние;
- `ParkingZone` — парковочная зона;
- `Ride` — аренда конкретного самоката конкретным пользователем;
- `AuditEntry` — запись о доставленном бизнес-событии.

Внешняя платёжная система, реальные GPS-устройства и телеметрия не реализуются: лабораторный стенд использует тестовые данные и фиксированные координаты.

## Роли

| Роль Keycloak | Назначение |
|---|---|
| `CUSTOMER` | Просмотр парка, начало/завершение собственных поездок, просмотр истории |
| `FLEET_MANAGER` | Добавление самокатов и парковочных зон; в демонстрационном realm также имеет `CUSTOMER` |
| `MECHANIC` | Просмотр парка, перевод самоката на обслуживание и возврат в доступный парк |
| `SERVICE` | Сервисная идентичность для вызова `recommendation-service` и доставки внутренних операций |
| `OPERATOR` | Управление диагностическим режимом сервиса рекомендаций |

Тестовые учётные записи локального realm: `student/student`, `fleet_manager/fleet_manager`, `mechanic/mechanic`. Сервисные учётные записи создаются Keycloak для соответствующих confidential clients. Это только локальные учебные пароли.

## Сервисы

| Сервис | Порт | Ответственность |
|---|---:|---|
| `gateway-service` | 8088 | BFF, OAuth2 Login, Redis session, маршрутизация и Token Relay |
| `scooter-service` | 8080 | Самокаты, парковки, поездки, PostgreSQL, Outbox |
| `recommendation-service` | 8083 | Ранжирование доступных самокатов по заряду и расстоянию |
| `audit-service` | 8081 | RabbitMQ consumer, Inbox, журнал событий; бизнес-HTTP API отсутствует |
| Keycloak | 8085 | OIDC, JWT и realm roles |

Инфраструктура: PostgreSQL (`scooter`, порт 5432; отдельная БД аудита на 5433), Redis (6379), RabbitMQ (5672/15672), Toxiproxy (8474/8666), Prometheus (9090), Grafana (3000), Tempo (3200), Loki (3100), OTLP Collector (4318) и Alertmanager (9093).

## Основные API через Gateway

Все пользовательские API доступны через `http://localhost:8088` после входа:

```http
GET    /api/parking_zones
POST   /api/parking_zones                 # FLEET_MANAGER
GET    /api/scooters
GET    /api/scooters/{id}
POST   /api/scooters                       # FLEET_MANAGER
GET    /api/scooters/{id}/recommendations  # CUSTOMER
POST   /api/rides                          # CUSTOMER; body: {"scooterId":"..."}
POST   /api/rides/{id}/complete            # только владелец поездки
GET    /api/rides/mine                     # CUSTOMER
POST   /api/scooters/{id}/maintenance      # MECHANIC
DELETE /api/scooters/{id}/maintenance      # MECHANIC
```

Создание самоката требует `modelName`, `serialNumber`, `parkingZoneId`, `batteryLevel` (0–100), `latitude` и `longitude`. Рекомендации строятся среди доступных самокатов в радиусе 3 км от выбранного самоката. Скоринг учитывает заряд (65%) и расстояние (35%); сервис возвращает score и объяснение ранжирования. Это детерминированная бизнес-логика, не ML.

## События

При старте поездки `scooter-service` в одной транзакции сохраняет `Ride` и событие `ride.started.v1` в Outbox. Событие содержит `rideId`, `scooterId`, `customerId`, `startedAt`, `requestId` и исходный `traceparent`. Outbox Relay публикует его в RabbitMQ. `audit-service` проверяет контракт, использует Inbox для дедупликации и сохраняет запись аудита в отдельную БД. Некорректные сообщения направляются в DLQ.

## Запуск локального стенда

Нужны Docker Desktop, JDK 21 и PowerShell 7 для лабораторных сценариев из `scripts/`. На macOS/Linux Maven Wrapper можно запускать через `bash ./mvnw`; в Windows — `./mvnw.cmd`.

1. Из корня проекта запустить инфраструктуру:

```bash
docker compose up -d
```

2. Дождаться готовности PostgreSQL, Redis, RabbitMQ и Keycloak. Затем собрать reactor:

```bash
bash ./mvnw -DskipTests install
```

3. Запустить сервисы в отдельных терминалах:

```bash
bash ./mvnw -pl audit-service spring-boot:run
bash ./mvnw -pl recommendation-service spring-boot:run
bash ./mvnw -pl scooter-service spring-boot:run
bash ./mvnw -pl gateway-service spring-boot:run
```

4. Открыть `http://localhost:8088`. Войти как `fleet_manager/fleet_manager` для наполнения парка или `student/student` для пользовательских операций.

Службу аудита рекомендуется запускать до первой публикации: она объявляет очередь и binding. Если маршрут ещё не существует, mandatory return оставляет событие в Outbox для повторной публикации.

## Проверки

Из PowerShell 7 в корне проекта:

```powershell
./scripts/wait-infrastructure.ps1
./scripts/smoke-health.ps1
Invoke-RestMethod http://localhost:8081/readyz
./scripts/verify-tracing.ps1
./scripts/verify-resilience.ps1
./scripts/verify-observability.ps1
./scripts/verify-messaging.ps1
./scripts/verify-idempotency.ps1
./mvnw.cmd test
```

Не запускайте одновременно сценарии, которые изменяют диагностический режим или останавливают RabbitMQ. Перед `verify-resilience` верните режим рекомендаций `NORMAL`. `verify-messaging` останавливает и восстанавливает только RabbitMQ своего Compose-проекта; затем проверяет pending Outbox, повторную доставку, Inbox-дедупликацию и DLQ.

Полный набор интеграционных тестов использует Testcontainers и требует доступного Docker daemon. Если Maven Wrapper не может скачать Maven из сети, сначала установите Maven локально либо обеспечьте доступ к Maven Central.

## Диагностические режимы рекомендаций

`recommendation-service` сохраняет лабораторные режимы `NORMAL`, `SLOW`, `FAIL`, управляемые ролью `OPERATOR` через `/internal/admin/failure-mode`. Они позволяют проверять тайм-ауты и Circuit Breaker. Вызов сервиса защищён service-to-service OAuth2 client credentials.

## Соответствие лабораторным

1. PostgreSQL, сущности самокатов/поездок/парковок, Flyway.
2. Серверные сессии, cookie, CSRF.
3. Keycloak, OAuth 2.0/OIDC/JWT, роли и service accounts.
5. Gateway/BFF, Redis session и Token Relay.
6. Request ID и W3C trace context через Gateway и сервисы.
7. Метрики, структурированные логи, трассы, Grafana/Prometheus/Loki/Tempo.
8. Connect/read timeout и общий бюджет ожидания рекомендаций.
9. Retry, Circuit Breaker, Bulkhead, RateLimiter, Toxiproxy и fallback.
10. Transactional Outbox, RabbitMQ publisher confirms/returns, Inbox, DLQ и интеграционные проверки.

Лабораторная № 4 отсутствует в предоставленном списке.
