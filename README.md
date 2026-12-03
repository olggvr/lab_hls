# School Platform — лабораторная работа №3

Микросервисная School Management System (ЛР2) + **авторизация и ролевая модель** (ЛР3):
Spring Security + JWT, RBAC (SUPERVISOR / TEACHER / STUDENT / PARENT), методы, логика которых
зависит от текущего пользователя, хранение паролей только в BCrypt. Дополнительно по замечаниям
преподавателя: файлы в S3 (Silo, MinIO-совместимый API), межсервисные изменения через Kafka, мгновенные уведомления (SSE)
и обновление конфигурации через Kafka (Spring Cloud Bus).

- Подготовка к защите ЛР3: [`LAB3_DEFENSE_THEORY.md`](LAB3_DEFENSE_THEORY.md)
- Запуск, Swagger и сценарий показа: [`LAB3_RUN_AND_DEMO.md`](LAB3_RUN_AND_DEMO.md)
- Теория ЛР2: [`LAB2_DEFENSE_THEORY.md`](LAB2_DEFENSE_THEORY.md)
- Сквозная демонстрация одной командой: [`scripts/lab3-demo.sh`](scripts/lab3-demo.sh)

## Архитектура

```text
                    POST /api/auth/login {username,password}
client ──────────────────────────────────────────────┐
  │  Authorization: Bearer <JWT>                     │
  ▼                                                  ▼
┌──────────────────────────────┐          ┌───────────────────┐  Feign + CB   ┌──────────────────┐
│ API Gateway :8080            │─────────▶│ Auth Service :8085│──────────────▶│ User Service     │
│ • JWT-фильтр (подпись, exp,  │          │ выпуск JWT (HS256)│ /internal/auth│ :8081 JPA        │
│   iss, roles)                │          └───────────────────┘   /verify     │ users, BCrypt,   │
│ • /internal/** → 403         │                                              │ RBAC-политики    │
│ • X-User-* из токена         │──────────────────────────────────────────────▶ @PreAuthorize    │
└──────┬───────────────────────┘                                              └───────┬──────────┘
       │ lb:// (Eureka)                                     сервисный JWT (ROLE_SERVICE) ▲ /internal/**
       ├──────────────▶ Assignment :8083 (Reactor + R2DBC) ─── WebClient + CB ──────────┤
       ├──────────────▶ Grades     :8084 (Reactor + JPA)   ─── Feign + CB / WebClient ──┤
       ├──────────────▶ Message    :8082 (Reactor + R2DBC) ─── WebClient + CB ──────────┘
       │                    ▲  SSE /api/notifications/stream
       └──────────────▶ File       :8086 ──────▶ Silo (S3/MinIO API) :9000
                          │
   ┌──────────────────────┴─────────── Kafka: 3 брокера (KRaft), RF=3, min.insync=2 ─────────────┐
   │ school.user.events        user → assignment, grades (синхронизация ФИО)                      │
   │ school.assignment.events  assignment → message (уведомление классу о новом ДЗ)               │
   │ school.grade.events       grades → message (уведомление ученику и родителям об оценке)       │
   │ school.file.events        file → message (файл загружен)                                    │
   │ school.notification.events message → все инстансы message (fan-out в SSE)                   │
   │ springCloudBus            config-server → все сервисы (обновление конфигурации)              │
   └───────────────────────────────────────────────────────────────────────────────────────────────┘
Config Server :8888 (git config-repo) · Eureka :8761 · Kafka UI :8090 · S3 console :9001
```

| Модуль | Ответственность | Стек |
|---|---|---|
| `libs/platform-common` | общий JWT (выпуск/проверка), роли, сервисные токены, контракты событий Kafka | Spring Security OAuth2 Resource Server, Nimbus JOSE, Spring Kafka |
| `auth-service` | вход по логину/паролю, выпуск JWT, `/api/auth/me` | Spring MVC + Feign + Resilience4j |
| `user-service` | пользователи (BCrypt), роли M:N, классы, учителя, ученики, родители, RBAC-политики | Spring MVC + JPA + Liquibase |
| `assignment-service` | ДЗ и решения с фильтрацией по пользователю, события ДЗ | WebFlux + R2DBC |
| `grades-service` | оценки (автор ДЗ), просмотр по роли, событие `grade.published` | WebFlux + JPA |
| `message-service` | сообщения, рассылки, уведомления из Kafka, SSE | WebFlux + R2DBC |
| `file-service` | загрузка/скачивание/удаление файлов, права по владельцу/роли | Spring MVC + AWS SDK v2 (S3/MinIO) |
| `api-gateway` | единая точка входа, JWT-фильтр, Swagger UI | Spring Cloud Gateway + WebFlux Security |
| `config-server` | конфигурация из git + рассылка обновлений по Kafka | Spring Cloud Config + Bus Kafka |
| `eureka-server` | service discovery | Spring Cloud Netflix Eureka |

## Соответствие ТЗ ЛР3

| Требование | Где реализовано |
|---|---|
| Spring Security + JWT в `Authorization: Bearer` | `auth-service` выпускает HS256-JWT; каждый сервис — OAuth2 Resource Server (`PlatformSecurityAutoConfiguration`, `JwtSupport`) |
| JWT-фильтр в Gateway | `GatewaySecurityConfig` (проверка подписи/срока/issuer/ролей), `AuthenticatedUserHeadersFilter` |
| Ролевая модель SUPERVISOR, TEACHER, STUDENT, PARENT | claim `roles` → authorities `ROLE_*`; `hasRole`/`hasAnyRole` в `@PreAuthorize` |
| Логика зависит от текущего пользователя | `AccessPolicy` (`@access.*` в user-service), `AssignmentAccess`/`Visibility`, `ReactiveGradeService.resolveGrades`, `ReactiveMessageService` (отправитель/получатель из JWT) |
| Учитель — только свои ученики и их родители | `@access.canViewStudent`, `canViewParentsOfStudent`, `canViewClassStudents`; оценки — только по своим ДЗ |
| Ученик — только свои оценки/ДЗ | `Visibility.classes(...)`, `resolveSubmittingStudent`, grades по `uid` |
| Родитель — только данные своих детей | `canViewStudent`, `canViewChildrenOfParent`, grades: `own.studentIds ⊇ target.studentIds` |
| SUPERVISOR — полный доступ | `isSupervisor()` во всех политиках |
| Пароль никогда не отдаётся | в `UserResponse` нет поля пароля, `passwordHash` с `@JsonIgnore`, `toString()` DTO маскирует пароль; тесты это проверяют |
| Пароли только в хешированном виде | `BCryptPasswordEncoder(10)`; хеш не покидает user-service (проверка — `/internal/auth/verify`) |
| Создание пользователей — только SUPERVISOR | `@PreAuthorize("hasRole('SUPERVISOR')")` на `POST /api/users`; первый админ — `SupervisorBootstrap` |
| Swagger с указанием ролей | у каждого метода `description = "Доступ: ..."`, схема `bearerAuth` и кнопка Authorize |
| Межсервисные вызовы | только `/internal/**` с сервисным JWT (`ROLE_SERVICE`), Gateway их не пропускает |

Из ЛР2 сохранено и доработано: Eureka, Config Server, Gateway, Feign, Circuit Breaker (4xx больше
не считаются отказом — `DownstreamRejectedException` в `ignoreExceptions`), Reactor + R2DBC
(assignment, message), Reactor + JPA (grades).

### Замечания преподавателя

| Замечание | Решение |
|---|---|
| «Сохранять файлы в S3» | `file-service` → Silo (S3/MinIO API, AWS SDK v2, path-style); владелец и имя — в metadata объекта |
| «Сервисы должны узнавать об изменении через Kafka» | `school.user.events`: смена ФИО → assignment/grades обновляют свои копии; ДЗ/оценки/файлы → `message-service` |
| «Notification сразу получал уведомления, а не запросом» | grades → Kafka вместо синхронного HTTP в message; клиент получает push по SSE `/api/notifications/stream` |
| «Конфиги с Kafka должны подгружаться» | (1) настройки Kafka — в `config-repo/common`; (2) Spring Cloud Bus поверх Kafka: `POST :8888/actuator/busrefresh` → все сервисы перечитывают конфиг |

## Запуск

Нужны Docker Compose, свободные порты `5432–5435`, `8080–8086`, `8090`, `8761`, `8888`, `9000–9001`.

```bash
cp .env.example .env
# обязательно задайте JWT_SECRET (>= 32 байт) и S3_SECRET_KEY, например:
#   JWT_SECRET=$(openssl rand -base64 48)
docker compose up -d --build
docker compose ps          # дождитесь healthy у всех сервисов
```

- API Gateway: http://localhost:8080, Swagger UI: http://localhost:8080/swagger-ui
- Eureka: http://localhost:8761 · Kafka UI: http://localhost:8090 · MinIO: http://localhost:9001

### Демо-учётки (Liquibase context `demo`, пароль у всех `Passw0rd!`)

| Логин | Роль | userId | Кто это |
|---|---|---|---|
| `admin` | SUPERVISOR | 1 | администратор |
| `ivanova` | TEACHER | 2 | математика, 7А и 7Б |
| `petrov` | TEACHER | 3 | русский язык, 7А и 7Б |
| `smirnov.a` | STUDENT | 4 | 7А (studentId 1) |
| `kuznetsova.o` | STUDENT | 5 | 7А (studentId 2) |
| `volkov.d` | STUDENT | 6 | 7Б (studentId 3) |
| `smirnova.e` | PARENT | 7 | мать smirnov.a |
| `kuznetsov.p` | PARENT | 8 | отец kuznetsova.o |

Без демо-данных (`USER_LIQUIBASE_CONTEXTS=` пусто) первый администратор создаётся из
`BOOTSTRAP_ADMIN_PASSWORD`.

## Демонстрация

Полный сценарий одной командой (нужны `curl` и `jq`):

```bash
./scripts/lab3-demo.sh
```

Вручную:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"ivanova","password":"Passw0rd!"}' | jq -r .accessToken)

curl -i localhost:8080/api/users                                         # 401 — без токена
curl -s localhost:8080/api/users/me -H "Authorization: Bearer $TOKEN" | jq # кто я
curl -i -X POST localhost:8080/api/users -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{}'                             # 403 — не SUPERVISOR
curl -s localhost:8080/api/students/1/parents -H "Authorization: Bearer $TOKEN" | jq  # свой ученик — ок
```

Мгновенные уведомления: в одном терминале

```bash
PARENT=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"smirnova.e","password":"Passw0rd!"}' | jq -r .accessToken)
curl -N localhost:8080/api/notifications/stream -H "Authorization: Bearer $PARENT"
```

в другом — учитель ставит оценку, и событие сразу приходит в первый терминал:

```bash
curl -s -X POST localhost:8080/api/assignments/1/grade -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"studentId":1,"grade":5}' | jq
```

### Обновление конфигурации через Kafka (Spring Cloud Bus)

```bash
CONFIG_SERVER_PROFILE=native docker compose up -d config-server   # конфиги читаются с хоста
# в config-repo/grades-service/application.yml: app.notifications.enabled: false
curl -X POST localhost:8888/actuator/busrefresh                     # событие уходит в топик springCloudBus
docker compose logs grades-service | grep "Keys refreshed"   # [app.notifications.enabled] — без рестарта
```

### Circuit Breaker (ЛР2) с токеном

```bash
docker compose stop user-service
for i in {1..6}; do curl -s -o /dev/null -w "HTTP %{http_code}\n" -X POST localhost:8080/api/messages \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"recipientIds":[4],"subject":"CB","body":"demo"}'; done            # 503 (fallback)
docker compose exec message-service wget -qO- localhost:8082/actuator/circuitbreakers   # OPEN
docker compose start user-service
```

## Сборка и тесты

```bash
mvn clean verify
```

Java 21, интеграционные тесты — Testcontainers (нужен запущенный Docker), JaCoCo ≥ 70% по сервисному слою.
Новые тесты ЛР3:

- `TokenIssuerTest` — подпись, срок, issuer, чужой ключ, сервисный токен;
- `user-service/SecurityIntegrationTest` — 401/403, BCrypt, пароль не возвращается, только SUPERVISOR создаёт
  пользователей, учитель/родитель/ученик видят только своё, `/internal/**` только для `ROLE_SERVICE`;
- `AuthApiIntegrationTest` — вход, 401 при неверном пароле, `/api/auth/me`;
- `GatewaySecurityTest` — 401 без токена и с поддельным токеном, `/internal/**` закрыт;
- `AssignmentServicesIntegrationTest`, `ReactiveGradeServiceIntegrationTest`,
  `ReactiveMessageServiceIntegrationTest` — видимость данных по ролям;
- `FileStorageServiceTest` — S3-метаданные, права, события.

## Конфигурация

- `config-repo/common/application.yml` — Eureka, Kafka (acks=all, idempotence), Spring Cloud Bus, JWT, Resilience4j;
- `config-repo/<service>/application.yml` — настройки сервиса;
- секреты (`JWT_SECRET`, `S3_SECRET_KEY`, пароли БД) — только в `.env`, в git их нет:
  config-repo содержит плейсхолдеры `${JWT_SECRET}`, значение подставляет сам сервис.
