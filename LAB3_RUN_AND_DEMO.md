# ЛР3: запуск, Swagger и сценарий защиты

Этот документ рассчитан на показ проекта преподавателю. Все внешние REST-запросы следует
отправлять через API Gateway на `http://localhost:8080`, а не напрямую на порты сервисов.

## 1. Что требуется на компьютере

- Docker Desktop с Docker Compose;
- свободные порты `5432-5435`, `8080-8086`, `8090`, `8761`, `8888`, `9000-9001`;
- для автоматического сценария — `curl` и `jq`;
- Java 21 и Maven нужны только для локального запуска тестов, но не для запуска в Docker.

Проверить окружение:

```bash
docker version
docker compose version
```

## 2. Первый запуск

Выполнять из корня репозитория:

```bash
cp .env.example .env
```

В `.env` обязательно заменить как минимум два значения:

```dotenv
JWT_SECRET=<случайная строка не короче 32 байт>
S3_SECRET_KEY=<пароль MinIO не короче 8 символов>
```

JWT-секрет удобно сгенерировать так:

```bash
openssl rand -base64 48
```

После этого собрать и поднять весь стенд:

```bash
docker compose up -d --build
docker compose ps
```

Первый запуск может занять несколько минут. Стенд готов, когда у контейнеров с healthcheck
состояние стало `healthy`. Текущие логи всех сервисов:

```bash
docker compose logs -f --tail=100
```

Логи одного сервиса, например Gateway:

```bash
docker compose logs -f api-gateway
```

Если образы уже собраны, в следующий раз достаточно:

```bash
docker compose up -d
```

Остановить проект, сохранив базы, Kafka и файлы:

```bash
docker compose down
```

Полный сброс демонстрационных данных:

```bash
docker compose down -v
docker compose up -d --build
```

`down -v` удаляет все Docker volumes проекта: базы данных, сообщения Kafka и объекты MinIO.

## 3. Адреса стенда

| Что открыть | Адрес | Для чего |
|---|---|---|
| Общий Swagger UI | http://localhost:8080/swagger-ui | Все публичные API через Gateway |
| API Gateway | http://localhost:8080 | Единая внешняя точка входа |
| Eureka | http://localhost:8761 | Зарегистрированные микросервисы |
| Config Server | http://localhost:8888 | Централизованная конфигурация |
| Kafka UI | http://localhost:8090 | Брокеры, топики, сообщения и consumer groups |
| S3 Console (Silo) | http://localhost:9001 | Файлы в S3/MinIO-совместимом хранилище |

В Silo Console нужно войти значениями `S3_ACCESS_KEY` и `S3_SECRET_KEY` из `.env`. Бакет по
умолчанию называется `school-files`.

Compose использует поддерживаемый fork Silo, поскольку публичный Docker-образ upstream MinIO
был удалён в 2026 году. Для приложения это прозрачно: сохранены S3 API, переменные `MINIO_*`,
web-консоль и формат данных MinIO.

Прямые порты сервисов (`8081-8086`) опубликованы для диагностики. На защите REST API лучше
вызывать только через `:8080`: так одновременно демонстрируются Gateway, Eureka-маршрутизация
и проверка JWT на входе.

## 4. Демо-пользователи

При стандартном `USER_LIQUIBASE_CONTEXTS=demo` пароль у всех пользователей — `Passw0rd!`.

| Логин | Роль | `userId` | Связь с данными |
|---|---:|---:|---|
| `admin` | SUPERVISOR | 1 | полный доступ |
| `ivanova` | TEACHER | 2 | учитель математики в 7А и 7Б |
| `petrov` | TEACHER | 3 | другой учитель |
| `smirnov.a` | STUDENT | 4 | ученик 7А, `studentId=1` |
| `kuznetsova.o` | STUDENT | 5 | ученица 7А, `studentId=2` |
| `volkov.d` | STUDENT | 6 | ученик 7Б, `studentId=3` |
| `smirnova.e` | PARENT | 7 | родитель `smirnov.a` |
| `kuznetsov.p` | PARENT | 8 | родитель другого ученика |

Здесь `userId` и `studentId` — разные идентификаторы разных сущностей. Например, у
`smirnov.a` `userId=4`, а `studentId=1`.

## 5. Как пользоваться общим Swagger

1. Открыть http://localhost:8080/swagger-ui.
2. В правом верхнем выпадающем списке выбрать нужную спецификацию:
   `Auth Service`, `User Service`, `Assignment Service`, `Grades Service`,
   `Message Service` или `File Service`.
3. В `Auth Service` раскрыть `POST /api/auth/login`, нажать **Try it out** и отправить:

```json
{
  "username": "admin",
  "password": "Passw0rd!"
}
```

4. Скопировать из ответа только значение поля `accessToken`, без кавычек.
5. Нажать **Authorize** вверху страницы и вставить токен. Для схемы Bearer в Swagger UI
   обычно нужно вставлять сам токен, без префикса `Bearer `. Нажать **Authorize**, затем
   **Close**.
6. После смены спецификации в выпадающем списке проверить значок замка. Если токен не
   сохранился, нажать **Authorize** ещё раз и вставить тот же токен.
7. Для проверки текущего пользователя вызвать `GET /api/auth/me` либо
   `GET /api/users/me` — в ответе должны быть логин и роли из JWT.

Чтобы показать другую роль, выполнить `POST /api/auth/login` с другой учётной записью,
зайти в **Authorize**, нажать **Logout** и авторизоваться новым токеном.

Ожидаемые статусы:

- `200/201/204` — операция разрешена и выполнена;
- `400` — тело запроса не прошло валидацию;
- `401` — JWT отсутствует, повреждён или просрочен;
- `403` — пользователь распознан, но его роль или связь с данными не разрешает операцию;
- `404` — объект не найден;
- `503` — зависимый сервис недоступен, сработал fallback/Circuit Breaker.

## 6. Где находятся ручки в Swagger

| Спецификация | Основные ручки | Кто использует |
|---|---|---|
| Auth Service | `POST /api/auth/login`, `GET /api/auth/me` | вход и проверка JWT |
| User Service | `/api/users`, `/api/students`, `/api/parents`, `/api/teachers`, `/api/classes`, `/api/subjects` | пользователи и школьный справочник |
| Assignment Service | `/api/assignments`, `/api/assignments/{id}/submissions` | ДЗ и решения |
| Grades Service | `POST /api/assignments/{id}/grade`, `GET /api/users/{id}/grades` | оценки с ролевой фильтрацией |
| Message Service | `/api/messages`, `/api/messages/broadcast`, `/api/notifications/stream` | сообщения, рассылка и SSE |
| File Service | `POST /api/files`, `GET /api/files/{id}`, `DELETE /api/files/{id}` | файлы в MinIO/S3 |

Swagger показывает описания доступа у операций. Внутренние `/internal/**` намеренно скрыты:
они предназначены для межсервисных вызовов с `ROLE_SERVICE`, а Gateway блокирует к ним
внешний доступ.

## 7. Рекомендуемый сценарий показа в Swagger

### Шаг 1. Аутентификация и содержимое JWT

В `Auth Service` войти как `admin`, затем вызвать `GET /api/auth/me`.

Что объяснить: auth-service проверяет логин и пароль через защищённый внутренний вызов
user-service, после чего выпускает подписанный HS256 JWT. В токене есть `sub`, `uid`, `roles`,
`iss`, `iat`, `exp`, `jti` и `typ`.

### Шаг 2. Показать 401

В **Authorize** нажать **Logout**, затем в `User Service` вызвать `GET /api/users/me`.
Ожидается `401 Unauthorized`. После этого снова установить токен администратора.

### Шаг 3. Пользователя создаёт только SUPERVISOR

Сначала войти как `ivanova` и вызвать `POST /api/users` с телом:

```json
{
  "username": "demo.student",
  "fullName": "Демонстрационный Ученик",
  "email": "demo.student@school.local",
  "phone": "+79990000000",
  "role": "STUDENT",
  "password": "Secret123"
}
```

Ожидается `403`. Затем повторить тот же запрос с токеном `admin` — ожидается `201`.
Если пользователь уже был создан на предыдущем показе, изменить логин и email либо выполнить
полный сброс volumes.

В ответе показать, что полей `password` и `passwordHash` нет. В базе хранится BCrypt-хеш,
а пароль ограничен 8-72 печатными ASCII-символами и должен содержать букву и цифру.

### Шаг 4. Логика зависит не только от роли, но и от пользователя

В `Grades Service` вызвать `GET /api/users/4/grades`:

1. с токеном `smirnova.e` — родитель своего ребёнка, ожидается `200`;
2. с токеном `kuznetsov.p` — родитель чужого ребёнка, ожидается `403`;
3. с токеном `smirnov.a` — ученик запрашивает собственные оценки, ожидается `200`;
4. изменить путь на `/api/users/5/grades` с токеном `smirnov.a` — ожидается `403`.

Это главный пример требования «логика меняется в зависимости от текущего пользователя».
Идентификатор пользователя берётся из проверенного JWT, а не из тела запроса.

Дополнительный короткий пример в `User Service`:

- `GET /api/students/1/parents` от `ivanova` — `200`, это ученик её класса;
- тот же запрос от `smirnov.a` — `403`, ученику нельзя смотреть контакты родителей.

### Шаг 5. Учитель создаёт ДЗ

Войти как `ivanova`, выбрать `Assignment Service` и вызвать `POST /api/assignments`:

```json
{
  "classId": 1,
  "subjectId": 1,
  "title": "Демонстрационное домашнее задание",
  "description": "Решить задачи 1-5",
  "dueDate": "2030-12-31"
}
```

Поле `teacherId` учитель не передаёт: автор определяется по JWT. В ответе сохранить `id`
задания. После создания `assignment-service` публикует событие Kafka, а `message-service`
формирует уведомления ученикам и родителям класса.

### Шаг 6. Поставить оценку и показать проверку автора ДЗ

Для гарантированного результата можно использовать демо-задание `assignmentId=1`. В
`Grades Service` с токеном `ivanova` вызвать `POST /api/assignments/1/grade`:

```json
{
  "studentId": 1,
  "grade": 5
}
```

Ожидается успешный ответ. Повторить с токеном `petrov` — ожидается `403`, потому что другой
учитель не является автором этого задания. После успешной оценки `grades-service` публикует
`grade.published`, а не вызывает notification по HTTP.

### Шаг 7. Показать S3 (Silo/MinIO API)

Войти как `smirnov.a`, выбрать `File Service`, вызвать `POST /api/files`, нажать
**Try it out**, выбрать небольшой `.txt`-файл и выполнить запрос. Сохранить `id` из ответа.

Затем:

- открыть MinIO Console, бакет `school-files`, и показать созданный объект;
- `GET /api/files/{id}` с токеном владельца — файл скачивается;
- тот же запрос с токеном учителя — разрешён;
- тот же запрос с токеном чужого родителя — `403`;
- удалять объект на защите необязательно; это позволит повторно показать его в MinIO.

Загрузка также создаёт событие `school.file.events` в Kafka.

## 8. Как показать мгновенное уведомление SSE

Swagger неудобен для долгоживущего SSE-соединения, поэтому эту часть лучше показать двумя
терминалами.

В первом получить токен родителя и открыть поток:

```bash
PARENT_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"smirnova.e","password":"Passw0rd!"}' | jq -r .accessToken)

curl -N http://localhost:8080/api/notifications/stream \
  -H "Authorization: Bearer $PARENT_TOKEN"
```

Во втором терминале получить токен учителя и поставить оценку:

```bash
TEACHER_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"ivanova","password":"Passw0rd!"}' | jq -r .accessToken)

curl -s -X POST http://localhost:8080/api/assignments/1/grade \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"studentId":1,"grade":5}' | jq
```

В первом терминале событие появляется автоматически. Цепочка показа:

```text
grades-service -> school.grade.events -> message-service -> БД сообщений
               -> school.notification.events -> SSE-подключение родителя
```

Клиент не опрашивает сервер; сервер сам отправляет событие в уже открытое соединение.

## 9. Как показать Kafka

Открыть http://localhost:8090, выбрать кластер `school`, затем **Topics**. Основные топики:

- `school.user.events` — изменения пользователей;
- `school.assignment.events` — создание/изменение ДЗ;
- `school.grade.events` — публикация оценок;
- `school.file.events` — загрузка и удаление файлов;
- `school.notification.events` — fan-out уведомлений по SSE;
- `springCloudBus` — обновление конфигурации без перезапуска сервисов.

У топика можно показать три партиции и replication factor 3. Кластер состоит из трёх Kafka
брокеров в KRaft-режиме, `min.insync.replicas=2`, producer использует `acks=all` и idempotence.

Состояние конкретного топика из терминала:

```bash
docker compose exec kafka-1 /opt/kafka/bin/kafka-topics.sh \
  --bootstrap-server kafka-1:9092 \
  --describe --topic school.grade.events
```

## 10. Как показать Config Server и Spring Cloud Bus

Обычный запуск использует профиль Config Server `git`. Для живой правки файлов с хоста
перед запуском установить в `.env`:

```dotenv
CONFIG_SERVER_PROFILE=native
```

Пересоздать Config Server и сервисы:

```bash
docker compose up -d --force-recreate config-server
docker compose up -d
```

Изменить refreshable-настройку, например `app.notifications.enabled` в
`config-repo/grades-service/application.yml`, затем вызвать:

```bash
curl -X POST http://localhost:8888/actuator/busrefresh
docker compose logs grades-service | grep 'Keys refreshed'
```

Config Server публикует событие в `springCloudBus`; сервисы перечитывают конфигурацию без
пересборки и рестарта. После демонстрации вернуть изменённое значение, снова выполнить
`busrefresh` и вернуть `CONFIG_SERVER_PROFILE=git`.

## 11. Как показать Circuit Breaker

Сначала получить токен учителя, затем остановить зависимый `user-service`:

```bash
docker compose stop user-service
```

Несколько раз вызвать создание сообщения:

```bash
for i in {1..6}; do
  curl -s -o /dev/null -w "HTTP %{http_code}\n" \
    -X POST http://localhost:8080/api/messages \
    -H "Authorization: Bearer $TEACHER_TOKEN" \
    -H 'Content-Type: application/json' \
    -d '{"recipientIds":[4],"subject":"CB demo","body":"Проверка"}'
done
```

Ожидается `503`, а состояние Circuit Breaker можно посмотреть так:

```bash
docker compose exec message-service \
  wget -qO- http://localhost:8082/actuator/circuitbreakers
```

Обязательно вернуть сервис:

```bash
docker compose start user-service
docker compose ps
```

## 12. Автоматический сценарий

Большую часть сценария JWT/RBAC/Kafka/SSE/S3 можно выполнить одной командой:

```bash
./scripts/lab3-demo.sh
```

Скрипт создаёт тестового пользователя со случайным логином и временный файл, проверяет
ожидаемые `401/403`, ставит оценку, создаёт ДЗ, принимает SSE и загружает файл в MinIO.
Перед запуском должны быть установлены `curl` и `jq`, а весь Compose-стенд — иметь состояние
`healthy`.

## 13. Структура репозитория

```text
lab_hls/
├── pom.xml                         родительский Maven multi-module проект
├── docker-compose.yml              весь стенд лабораторной
├── .env.example                    шаблон переменных и секретов
├── config-repo/                    конфигурация, которую раздаёт Config Server
│   ├── common/application.yml      JWT, Kafka, Eureka, Circuit Breaker, общие настройки
│   └── <service>/application.yml   порт, БД и настройки конкретного сервиса
├── libs/
│   └── platform-common/            JWT, роли, service token, Kafka-контракты и автоконфигурация
├── infrastructure/
│   ├── eureka-server/              service discovery
│   ├── config-server/              Spring Cloud Config + Bus Kafka
│   └── api-gateway/                маршруты, проверка JWT, общий Swagger
├── services/
│   ├── auth-service/               логин и выпуск JWT
│   ├── user-service/               пользователи, роли, классы и BCrypt
│   ├── assignment-service/         ДЗ и решения, WebFlux + R2DBC
│   ├── grades-service/             оценки, Reactor + JPA
│   ├── message-service/            сообщения, Kafka consumers и SSE
│   └── file-service/               S3/MinIO и права на файлы
├── scripts/
│   └── lab3-demo.sh                автоматическая демонстрация
└── LAB3_DEFENSE_THEORY.md          теория и ответы на вопросы
```

Типичная структура внутри сервиса:

```text
src/main/java/com/lab/.../
├── api/ или controller/            HTTP-контроллеры и DTO
├── service/                         бизнес-логика и транзакции
├── repository/                      JPA/R2DBC-доступ к данным
├── entity/ или model/               модели хранения
├── security/                        SecurityFilterChain и правила доступа
├── integration/                     Feign/WebClient к другим сервисам
├── event/ или messaging/            Kafka producer/consumer
└── exception/                       обработка ошибок
src/main/resources/
└── db/changelog/ или db/migration/  миграции базы данных
src/test/                            unit- и integration-тесты
```

## 14. Что открыть в IDE на защите

В таком порядке удобно объяснять реализацию:

1. `docker-compose.yml` — все контейнеры, четыре БД, три Kafka-брокера, MinIO и сервисы.
2. `config-repo/api-gateway/application.yml` — явные внешние маршруты и агрегированный Swagger.
3. `libs/platform-common/.../security` — общая проверка и выпуск JWT.
4. `services/auth-service/.../AuthController.java` — login и `/me`.
5. `services/user-service/.../security/AccessPolicy.java` — доступ по связи текущего пользователя с данными.
6. `services/user-service/.../controller/UserController.java` — `@PreAuthorize`, создание только SUPERVISOR.
7. `services/assignment-service/.../security` и `services/grades-service/.../service` — видимость по ролям.
8. Kafka producer/consumer в сервисах — асинхронное распространение изменений.
9. `services/message-service/.../notification/NotificationController.java` — SSE.
10. `services/file-service/...` — AWS SDK, MinIO и проверки владельца.
11. Тесты `SecurityIntegrationTest`, `AuthApiIntegrationTest`, `GatewaySecurityTest` — доказательство 401/403, BCrypt и RBAC.

## 15. Короткий план защиты на 7-10 минут

1. Открыть `docker compose ps`, Eureka и общий Swagger — показать, что весь стенд работает.
2. Login → JWT; без токена получить 401.
3. Учителем попробовать создать пользователя → 403; администратором → 201; пароля в ответе нет.
4. Своим и чужим родителем запросить оценки одного ученика → 200 и 403.
5. Учителем поставить оценку, одновременно показать мгновенное SSE-уведомление родителю.
6. Открыть Kafka UI и показать `school.grade.events`/`school.notification.events`, три брокера и реплики.
7. Загрузить файл через Swagger и показать объект в MinIO.
8. В IDE кратко показать Gateway, `AccessPolicy`, `@PreAuthorize`, BCrypt и Kafka consumer.
9. Если останется время — Spring Cloud Bus либо Circuit Breaker.

Для теоретических вопросов использовать `LAB3_DEFENSE_THEORY.md`.
