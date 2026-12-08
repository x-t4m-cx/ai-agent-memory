# AI Agent Memory

Система долговременной памяти для управления ИИ-агентами.

## Назначение проекта

Разработка серверной системы, обеспечивающей хранение, извлечение и управление долговременной памятью ИИ-агентов с изоляцией данных по проектам.

## Архитектура

Проект разрабатывается на основе микросервисной архитектуры.

Основные компоненты:

- `user-project-service` — управление пользователями и проектами.
- `embedding-service` — создание векторных представлений.
- [`anonymization-service`](services/anonymization-service/README.md) — локальное обезличивание и извлечение фактов.
- `conversation-memory-service` — работа с историей диалогов и памятью.
- `search-warmup-service` — поиск и подготовка контекста.
- `platform-service` — платформенные операции и взаимодействие компонентов.
- `gateway` — API Gateway.
- `mcp-server` — интеграция с ИИ-агентами через MCP.
- `admin-web` — веб-интерфейс администратора.
- `developer-web` — веб-интерфейс разработчика.

## Инфраструктура

- PostgreSQL — хранение структурированных данных.
- Qdrant — векторное хранилище.
- Kafka — асинхронный обмен сообщениями.
- MinIO — объектное хранилище.

## Структура репозитория

- `services/` — backend-микросервисы.
- `gateway/` — API Gateway.
- `mcp-server/` — MCP Server.
- `admin-web/` — интерфейс администратора.
- `developer-web/` — интерфейс разработчика.
- `infrastructure/` — конфигурация инфраструктуры.
- `docs/` — документация проекта.
- `scripts/` — вспомогательные скрипты.

## user-project-service

Сервис `services/user-project-service` (Java 21, Spring Boot 4.2, PostgreSQL 17,
Liquibase) управляет пользователями, проектами, участниками проектов и
ИИ-агентами. Он является единственным источником истины о правах доступа к
данным долговременной памяти и предоставляет внутренний API проверки доступа
для остальных сервисов.

Возможности:

- регистрация и вход по логину/паролю; пароли хранятся только как Argon2id-хэши;
- серверные сессии на Bearer-токенах: абсолютный срок жизни, завершение по
  неактивности, отзыв при выходе, автоматическая очистка истёкших сессий;
- роли `ADMIN`/`DEVELOPER`; управление проектами и участниками;
- ИИ-агенты с API-ключами (в БД хранятся только SHA-256-хэш и префикс ключа);
- внутренний API `/api/v1/internal/**` для проверки доступа пользователей и
  агентов (защищён заголовком `X-Internal-Api-Key`);
- ошибки в формате RFC 9457 (`application/problem+json`).

### Быстрый старт

```bash
# 1. Подготовить переменные окружения
cp .env.example .env            # Windows: Copy-Item .env.example .env
# заполнить пароли в .env

# 2. Поднять PostgreSQL и применить инфраструктурные скрипты
docker compose up -d postgres
pwsh ./scripts/setup-postgres.ps1

# 3. Запустить сервис (порт 8081)
cd services/user-project-service
./mvnw spring-boot:run
```

Проверка работоспособности: `GET http://localhost:8081/actuator/health`.

### Запуск в Docker

Сервис включён в корневой `docker-compose.yml` и работает в одной сети с
PostgreSQL. Контейнер слушает `8081`, на хост порт публикуется как
`127.0.0.1:${USER_PROJECT_PORT:-8081}`.

```bash
# 1. Инфраструктура и роли БД (один раз для нового тома PostgreSQL)
docker compose up -d postgres
pwsh ./scripts/setup-postgres.ps1

# 2. Сборка и запуск сервиса (вместе с остальными сервисами — без --build)
docker compose up -d --build user-project-service

# Статус, логи, остановка только этого сервиса
docker compose ps user-project-service
docker compose logs -f user-project-service
docker compose stop user-project-service
```

Внутри контейнера `DB_URL` указывает на `postgres:5432`, а
`USER_PROJECT_DB_PASSWORD`, `INTERNAL_API_KEY`, `SESSION_*` и `JAVA_OPTS`
берутся из `.env`/окружения (см. `.env.example`). Сервис стартует после
healthy-статуса PostgreSQL (`depends_on: condition: service_healthy`).

Для первой сборки образа нужны сеть (Maven Central) и ~1–2 ГБ свободной
памяти: Maven-сборка идёт внутри контейнера. Если Docker Desktop ограничен по
RAM (Settings → Resources), увеличьте лимит или остановите тяжёлые контейнеры
(например, `embedding-service`) на время сборки.

### Переменные окружения

Значения по умолчанию заданы в
`services/user-project-service/src/main/resources/application.yaml`, полный
шаблон — в `.env.example`.

| Переменная                  | Назначение                                         | По умолчанию |
|-----------------------------|----------------------------------------------------|--------------|
| `SERVER_PORT`               | HTTP-порт сервиса (локальный запуск)               | `8081`       |
| `USER_PROJECT_PORT`         | Порт на хосте для `docker compose`                 | `8081`       |
| `DB_URL`                    | JDBC URL базы `user_project_db`                    | `jdbc:postgresql://localhost:5432/user_project_db` |
| `DB_USERNAME`               | Роль БД                                            | `user_project_app` |
| `USER_PROJECT_DB_PASSWORD`  | Пароль роли БД                                     | —            |
| `DB_POOL_SIZE`              | Размер пула HikariCP                               | `10`         |
| `SESSION_IDLE_TIMEOUT`      | Период неактивности до завершения сессии           | `30m`        |
| `SESSION_ABSOLUTE_TIMEOUT`  | Абсолютный срок жизни сессии                       | `12h`        |
| `SESSION_TOUCH_INTERVAL`    | Минимальный интервал обновления активности сессии  | `1m`         |
| `INTERNAL_API_KEY`          | Общий секрет внутреннего API                       | — (выключен) |

### Тесты и качество кода

```bash
cd services/user-project-service

./mvnw -B -ntp test -Dtest='*Test'   # модульные тесты (без Docker)
./mvnw -B -ntp test -Dtest='*IT'     # интеграционные тесты (Testcontainers, нужен Docker)
./mvnw -B -ntp verify                # тесты + Checkstyle + форматирование + JaCoCo (LINE >= 50%)
./mvnw -B -ntp formatter:format      # переформатирование исходников (меняет файлы)
```

Конфигурация качества:

- `config/checkstyle/checkstyle.xml` — Checkstyle 10.12.5 (табы, длина строки 120,
  импорты, именование, фигурные скобки, trailing whitespace);
- `config/checkstyle/suppressions.xml` — подавление `MethodName` только для пакета
  `repository` (Spring Data JPA формирует имена производных запросов с `_`,
  например `findAllByProject_Id`); остальные проверки действуют для репозиториев
  как обычно, других подавлений нет;
- `config/eclipse-java-formatter.xml` — профиль Eclipse Java Formatter
  (4 пробела, длина строки 120, LF, UTF-8);
- `.editorconfig` — общие правила для редакторов.

CI (`.github/workflows/ci.yml`) содержит job `user-project-service`, который
выполняет `./mvnw -B -ntp verify` на JDK 21 с Maven-кэшем и загружает отчёты
тестов и покрытия.

### Документация сервиса

- [API: эндпоинты, форматы запросов/ответов, ошибки](docs/api/user-project-service.md)
- [Архитектура: компоненты, модель данных, матрица доступа](docs/architecture/user-project-service.md)
- [Безопасность: Argon2id, политика паролей, оценка стойкости](docs/security/password-storage.md)
- [Тестирование: уровни тестов, Testcontainers, JaCoCo](docs/testing/user-project-service.md)
- [Postman: готовая коллекция для демонстрации сервиса](services/user-project-service/postman/README.md)
