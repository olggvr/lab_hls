# School Platform — лабораторная работа №3

Микросервисная School Management System из ЛР2 с авторизацией и ролевой моделью ЛР3:
Spring Security, JWT в `Authorization: Bearer`, роли `SUPERVISOR`, `TEACHER`, `STUDENT`, `PARENT`,
BCrypt и методы, результат которых зависит от текущего пользователя.

Файлового сервиса, S3/MinIO и Kafka в этой ветке нет. Решение ДЗ хранится как текст.
Полная версия для следующей лабораторной сохранена в ветке `feature/lab4-file-service`.

## Сервисы

| Модуль | Ответственность | Стек |
|---|---|---|
| `auth-service` | вход по логину/паролю, выпуск JWT | Spring MVC, Feign |
| `user-service` | пользователи, роли, классы, учителя, ученики, родители | MVC, JPA, Liquibase |
| `assignment-service` | ДЗ и текстовые решения | WebFlux, R2DBC |
| `grades-service` | оценки и ролевая видимость | Reactor, JPA |
| `message-service` | личные сообщения, рассылки, локальная SSE-доставка | WebFlux, R2DBC |
| `api-gateway` | единая точка входа, JWT-фильтр, общий Swagger | Spring Cloud Gateway |
| `config-server` | конфигурация из `config-repo` | Spring Cloud Config |
| `eureka-server` | service discovery | Eureka |

## Запуск

Нужны Java 21, Maven, Docker и Docker Compose.

```bash
cp .env.example .env
# задать JWT_SECRET длиной не менее 32 байт
docker compose up -d --build
docker compose ps
```

Основные адреса:

- Gateway и Swagger UI: <http://localhost:8080/swagger-ui>
- Eureka: <http://localhost:8761>
- Config Server: <http://localhost:8888>

В Swagger сначала вызвать `POST /api/auth/login`, скопировать `accessToken`, нажать **Authorize** и
вставить токен. Префикс `Bearer` Swagger добавит сам.

## Демо-учётки

Пароль у всех: `Passw0rd!`.

| Логин | Роль | userId |
|---|---|---:|
| `admin` | SUPERVISOR | 1 |
| `ivanova` | TEACHER | 2 |
| `petrov` | TEACHER | 3 |
| `smirnov.a` | STUDENT | 4 |
| `kuznetsova.o` | STUDENT | 5 |
| `volkov.d` | STUDENT | 6 |
| `smirnova.e` | PARENT | 7 |
| `kuznetsov.p` | PARENT | 8 |

## Демонстрация

```bash
./scripts/lab3-demo.sh
```

Скрипт показывает 401/403, вход и JWT, создание пользователя только SUPERVISOR,
видимость данных по ролям, текстовую сдачу ДЗ, выставление оценки и SSE-сообщения.

Пример текстового решения:

```http
POST /api/assignments/{assignmentId}/submissions
Authorization: Bearer <student-jwt>
Content-Type: application/json

{"content":"1/2 + 1/3 = 5/6. Ответ: 5/6."}
```

## Тесты

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn clean verify
```

Интеграционные тесты используют Testcontainers, поэтому Docker должен быть запущен.

## Конфигурация

- `config-repo/common/application.yml` — Eureka, JWT, Feign и Resilience4j;
- `config-repo/<service>/application.yml` — настройки конкретного сервиса;
- секреты и пароли БД — только в `.env`.
