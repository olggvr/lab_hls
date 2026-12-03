# ЛР3 — авторизация и ролевая модель: шпаргалка к защите

## 1. Как устроен вход (поток запроса)

1. `POST /api/auth/login {username, password}` → Gateway пропускает без токена → **auth-service**.
2. auth-service через **Feign** (с Circuit Breaker) вызывает `POST /internal/auth/verify` в **user-service**.
   Вызов подписан **сервисным JWT** (роль `SERVICE`).
3. user-service находит пользователя и сравнивает пароль с BCrypt-хешем: `passwordEncoder.matches(raw, hash)`.
   Хеш **не покидает** user-service. Для несуществующего логина всё равно выполняется BCrypt по фиктивному хешу,
   чтобы по времени ответа нельзя было понять, есть ли такой пользователь.
4. auth-service выпускает JWT (HS256) с claim'ами `sub` (логин), `uid` (users.id), `roles`, `typ=user`, `iss`, `iat`, `exp`, `jti`.
5. Дальше клиент шлёт `Authorization: Bearer <JWT>`:
   - **Gateway** проверяет подпись, срок, издателя и наличие ролей; без токена → 401; `/internal/**` → 403;
   - **каждый сервис** проверяет токен ещё раз (zero trust: прямой доступ к порту сервиса не обходит защиту)
     и применяет правила по ролям и по текущему пользователю.

## 2. Почему JWT и почему HS256

- **Stateless**: сервер не хранит сессии, любой инстанс любого сервиса проверяет токен сам — это нужно для микросервисов
  и горизонтального масштабирования.
- **HS256** (HMAC + общий секрет): секрет есть у всех сервисов, задаётся переменной окружения `JWT_SECRET`
  (в git только плейсхолдер `${JWT_SECRET}`), длина ≥ 32 байт — проверяется при старте (`JwtProperties`).
- Альтернатива — **RS256**: подписывает только auth-service закрытым ключом, остальные проверяют открытым (JWKS).
  Это лучше, если сервисам нельзя доверить секрет. Переход: заменить `JwtSupport`/`TokenIssuer`, интерфейс не меняется.
- Минусы JWT: токен нельзя мгновенно «отозвать» до истечения `exp`. Поэтому TTL короткий (30 мин).
  Если нужен отзыв — refresh-токены + denylist по `jti`.

## 3. Что проверяется в токене (`JwtSupport.validator`)

| Проверка | Зачем |
|---|---|
| подпись HS256 | токен выпущен нашим auth-service и не изменён |
| `exp`/`nbf` (+60 с допуск) | просроченный токен не работает |
| `iss = school-auth` | токен другого издателя отклоняется |
| `roles` не пуст | без ролей нечего авторизовывать |
| `typ ∈ {user, service}`, у `user` есть `uid` | защищает от «урезанных» токенов |

Роли → authorities: `roles: ["TEACHER"]` → `ROLE_TEACHER` (`JwtGrantedAuthoritiesConverter`, claim `roles`, префикс `ROLE_`).
Поэтому работают `hasRole('TEACHER')` и `hasAnyRole(...)`.

## 4. Ролевая модель (RBAC) и динамическая логика

Два уровня:

1. **Грубый (URL)** — `SecurityFilterChain`: `/api/**` → authenticated, `/internal/**` → `ROLE_SERVICE`,
   Swagger/health — открыты, остальное — `denyAll`.
2. **Точный (метод)** — `@PreAuthorize` + бизнес-правила, зависящие от текущего пользователя.

| Метод | SUPERVISOR | TEACHER | STUDENT | PARENT |
|---|---|---|---|---|
| `POST /api/users` | ✅ | ❌ 403 | ❌ | ❌ |
| `GET /api/users/{id}` | ✅ | только себя | только себя | только себя |
| `GET /api/students/{id}` | ✅ | ученики своих классов | только себя | только свои дети |
| `GET /api/students/{id}/parents` (контакты) | ✅ | ученики своих классов | ❌ | свой ребёнок |
| `GET /api/classes/{id}/students` | ✅ | свои классы | ❌ | ❌ |
| `GET /api/teachers/{id}` (контакты учителя) | ✅ | ✅ | ✅ | ✅ |
| `GET /api/assignments` | все | свои ДЗ | ДЗ своего класса | ДЗ классов детей |
| `POST/PUT/DELETE /api/assignments` | ✅ (указывает teacherId) | только свои | ❌ | ❌ |
| `POST /api/assignments/{id}/submissions` | за любого ученика | ❌ | только от своего имени | ❌ |
| `POST /api/assignments/{id}/grade` | ✅ | только автор ДЗ | ❌ | ❌ |
| `GET /api/users/{id}/grades` | ✅ | свои ученики, только свои ДЗ | только свои | только дети |
| `POST /api/messages/broadcast` | ✅ | ✅ | ❌ | ❌ |
| `GET /api/messages/{id}` | ✅ | отправитель/получатель | отправитель/получатель | отправитель/получатель |
| `GET /api/files/{id}` | ✅ | ✅ (проверка решений) | только свои | только свои |

**Главный принцип:** идентификатор «кто я» берётся **только из JWT** (`CurrentUser.get()` / `CurrentUser.reactive()`),
а не из тела запроса. Раньше (ЛР2) в запросах были `senderId`, `teacherId`, `?userId=` — их можно было подменить.
Теперь отправитель сообщения, автор ДЗ, ученик, сдающий решение, и владелец «входящих» — это текущий пользователь.

Где код:
- user-service: `security/AccessPolicy` — бин `@access`, вызывается из SpEL: `@PreAuthorize("@access.canViewStudent(#id)")`;
- assignment-service: `security/AssignmentAccess` + `Visibility` (all / teacherUserId / classIds) → разные запросы к R2DBC;
- grades-service: `ReactiveGradeService.resolveGrades` — сравнение «зоны видимости» текущего и целевого пользователя;
- зона видимости приходит из user-service: `GET /internal/directory/access-scope/{userId}` → `{role, teacherId, studentIds, classIds}`.

## 5. Пароли

- Хранение: только `BCryptPasswordEncoder(10)` — соль внутри хеша (`$2a$10$<22 символа соли><31 символ хеша>`),
  cost=10 → 2^10 итераций, перебор медленный.
- Политика: 8–72 печатных ASCII-символа, латинская буква + цифра. ASCII нужен, чтобы 72 символа были ровно 72 байтами — пределу BCrypt.
- Пароль **никогда не отдаётся**: в `UserResponse` нет поля; поле сущности `passwordHash` с `@JsonIgnore`;
  DTO с паролем переопределяют `toString()` (пароль не попадёт в логи); ответ логина `Cache-Control: no-store`.
- Смена пароля: `PUT /api/users/me/password` (нужен текущий), сброс админом: `PUT /api/users/{id}/password`.
- Первый администратор: если нет ни одного SUPERVISOR и задан `BOOTSTRAP_ADMIN_PASSWORD` — создаётся при старте.

## 6. Межсервисная безопасность

- Внутренние API — только `/internal/**`, их требование: `hasRole('SERVICE')`.
- Сервисный токен выпускает **сам вызывающий сервис** (`ServiceTokenProvider`, кэш, перевыпуск за 30 с до истечения):
  - Feign — `RequestInterceptor` добавляет `Authorization`;
  - WebClient — `ExchangeFilterFunction` (выпуск токена вынесен на `boundedElastic`, чтобы не блокировать event-loop).
- Пользователю роль `SERVICE` выдать нельзя (`TokenIssuer` бросает исключение).
- Gateway: `/internal/**` → `denyAll`, discovery-locator выключен (нет обходных маршрутов `/{service}/**`),
  входящие `X-User-*` удаляются и заполняются из проверенного токена.

## 7. Kafka (замечания преподавателя)

- **Кластер**: 3 брокера в KRaft-режиме (без ZooKeeper), `replication.factor=3`, `min.insync.replicas=2`.
  Producer: `acks=all` + `enable.idempotence=true` → запись подтверждается, когда её получили ≥ 2 реплики,
  без дублей при ретраях. Переживает падение одного брокера без потери подтверждённых записей.
- **Топики** создаются приложением (`KafkaAdmin.NewTopics` в `PlatformKafkaAutoConfiguration`), ключ = id агрегата →
  события одного объекта в одной партиции → порядок сохраняется.
- **Сервисы узнают об изменениях через Kafka**: user-service после коммита (`@TransactionalEventListener(AFTER_COMMIT)`)
  публикует `UserChangedEvent`; assignment/grades обновляют денормализованные ФИО — без синхронных вызовов.
- **Уведомления сразу, а не запросом**: grades больше не вызывает message-service по HTTP — публикует `grade.published`.
  message-service сохраняет уведомление и публикует `NotificationEvent` в `school.notification.events`;
  каждый инстанс message-service читает его своей consumer group и отдаёт подключённым клиентам по **SSE**
  (`GET /api/notifications/stream`) — клиенту не нужно опрашивать `/inbox`.
- **Надёжность консьюмеров**: at-least-once; `DefaultErrorHandler` — 3 повтора, затем `<topic>.DLT`;
  идемпотентность — таблица `processed_events` (`INSERT ... ON CONFLICT DO NOTHING` в той же транзакции).
- **Конфиги с Kafka**: (1) все настройки Kafka приходят из Config Server; (2) Spring Cloud Bus поверх Kafka:
  `POST /actuator/busrefresh` на config-server → `RefreshRemoteApplicationEvent` в топик `springCloudBus` →
  каждый сервис перечитывает конфигурацию (пример — `app.notifications.enabled` в grades-service).

## 8. S3 (Silo, MinIO-совместимый API)

- `file-service` использует AWS SDK v2 с path-style адресацией — тот же код работает с настоящим Amazon S3.
- В Compose запущен поддерживаемый fork Silo: upstream MinIO удалил публичные образы в 2026 году,
  при этом Silo сохраняет S3/Admin API, `MINIO_*`, web-консоль и формат данных.
- Ключ объекта — UUID; владелец, имя файла и дата — в user metadata объекта (отдельная БД не нужна).
- Проверки: размер ≤ 10 МБ, белый список MIME, имя очищается от пути (`../`), невалидный id → 404 без запроса в S3.
- Права: загрузка — любой аутентифицированный; скачивание — владелец, TEACHER, SUPERVISOR; удаление — владелец/SUPERVISOR.
- Событие `file.UPLOADED/DELETED` → Kafka.

## 9. Частые вопросы

- **Чем аутентификация отличается от авторизации?** Аутентификация — «кто ты» (логин/пароль → JWT, проверка подписи).
  Авторизация — «что тебе можно» (роли, `@PreAuthorize`, правила по данным).
- **401 или 403?** 401 — нет/невалидный токен (не знаем, кто это). 403 — знаем, кто это, но прав не хватает.
- **Почему CSRF выключен?** Нет cookie-сессий: токен передаётся в заголовке, браузер не подставит его автоматически.
- **Почему проверка и в Gateway, и в сервисах?** Defense in depth: порт сервиса доступен в сети напрямую,
  да и внутренняя сеть не должна быть «зоной доверия».
- **Где хранится секрет?** В `.env` → переменная окружения контейнера; в git и в Config Server — только `${JWT_SECRET}`.
- **Как отозвать токен?** Короткий TTL; при необходимости — denylist по `jti` или refresh-токены.
- **Что если user-service упал во время логина?** Feign + Circuit Breaker → fallback → 503 «вход невозможен», auth-service не падает.
- **Почему 4xx от другого сервиса не открывает Circuit Breaker?** Это не отказ сервиса, а отказ в доступе/нет объекта:
  `DownstreamRejectedException` в `ignoreExceptions`, клиенту возвращается исходный статус.
