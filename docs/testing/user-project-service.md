# user-project-service — стратегия тестирования

## Цели

- Проверить бизнес-правила сервиса (аутентификация, сессии, права доступа,
  управление проектами, участниками и агентами).
- Проверить фактическое поведение хранилища и миграций Liquibase на настоящем
  PostgreSQL 17, а не на H2.
- Не дать регрессиям пройти незамеченными: покрытие строк логики не ниже 50%
  (JaCoCo), Checkstyle и проверка форматирования обязательны на `verify`.

## Уровни тестов

### Модульные тесты (`*Test`)

Расположены в пакетах `auth`, `user`, `project`, `agent`, `access`, `security`,
`config`. Работают без базы данных: зависимости сервисов подменяются Mockito 5.24
(`@MockitoBean` в web-тестах, `Mockito.mock` в юнит-тестах), контроллеры
проверяются через `MockMvc` с мок-сервисами.

Покрывают:

- `AuthService`, `SessionService`, `SessionTokens` — вход, регистрация, отзыв и
  проверка сессий, хэширование токенов;
- `UserService`, `ProjectService`, `AgentService` — правила ролей и участие в
  проектах, конфликты и ошибки 400/403/404/409;
- `AccessControlService`, `ApiKeySupport` — проверки внутреннего API,
  constant-time сравнение ключей;
- `SecurityConfig`-фильтры (`SessionAuthenticationFilter`, `InternalApiKeyFilter`,
  `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`) — 401/403 и
  заголовки;
- DTO-валидация (`RegisterRequest`, `LoginRequest`) и параметры безопасности
  (`SecurityProperties`).

### Интеграционные тесты хранилища (`*IT`)

Поднимают настоящий PostgreSQL 17 в Docker через Testcontainers 2.0.5
(образ `postgres:17.12-alpine`, фиксирован для воспроизводимости). Профиль
`test`, `spring.jpa.hibernate.ddl-auto: validate`: схема создаётся только
Liquibase, Hibernate сверяет с ней маппинг сущностей.

Базовый класс — `com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest`:

- `@SpringBootTest` + `@ActiveProfiles("test")`;
- статическое поле `PostgreSQLContainer` с БД `user_project_db`, пользователем
  `user_project_app` и тестовым паролем;
- `@DynamicPropertySource` передаёт в контекст `spring.datasource.url/username/password`;
- контейнер запускается один раз в статическом блоке (`static { POSTGRESQL.start(); }`),
  поэтому весь прогон использует одну базу и один кэшированный Spring-контекст.
  Причина: в Testcontainers 2.0.5 JUnit-расширение `@Testcontainers` пересоздаёт
  статический `@Container` при переходе к следующему тестовому классу, из-за чего
  кэшированный контекст начинает ссылаться на остановленную базу. Остановку
  контейнера при завершении JVM выполняет Ryuk.

Каждый тестовый класс помечен `@Transactional`: изменения откатываются после
каждого теста, поэтому сценарии не влияют друг на друга и не требуют очистки.
Где проверяются ограничения БД, используются `saveAndFlush`
+ `assertThrows(DataIntegrityViolationException.class)` или прямой SQL через
`JdbcTemplate` c ожиданием `DataIntegrityViolationException`.

| Тестовый класс                | Что проверяется                                                                 |
|-------------------------------|---------------------------------------------------------------------------------|
| `UserRepositoryIT`            | сохранение/поиск по логину, `existsByLogin`, поиск по роли, уникальность логина, связь `user_roles`, сортировка |
| `UserSessionRepositoryIT`     | поиск по `token_hash`, сессии пользователя, `deleteExpiredOrIdle` по трём условиям (истечение, отзыв, простой), `deleteAllByUserId`, уникальность `token_hash`, каскадное удаление сессий при удалении пользователя |
| `ProjectRepositoryIT`         | проекты по участию пользователя, сортировка по `created_at` desc, каскадное удаление участников и привязок агентов при удалении проекта |
| `ProjectMemberRepositoryIT`   | `existsByProject_IdAndUser_Id`, `countByProject_Id`, поиск по проекту/пользователю, удаление участия, запрет дубликата PK, каскад при удалении пользователя |
| `AgentRepositoryIT`           | поиск по `api_key_hash`, `existsByApiKeyHash`, агенты владельца, агент без владельца, сортировка по `created_at`, уникальность `api_key_hash` |
| `AgentProjectRepositoryIT`    | проверка и удаление привязки, поиск по агенту/проекту, запрет дубликата PK, каскад при удалении агента |
| `LiquibaseMigrationIT`        | обе миграции применены, состав таблиц, предзаполненные роли, уникальные ограничения, внешние ключи, NULL/NOT NULL после миграции 002, каскадное удаление сессий, отказы БД при дубликатах и висячих ссылках |
| `UserProjectAccessE2EIT`      | сквозные сценарии через HTTP (MockMvc): регистрация/вход, проекты, участники, агенты, internal API, жизненный цикл сессий |

### Чего в сервисе нет

`user-project-service` не работает с векторным индексом и не вызывает внешние
LLM. Тесты векторного поиска (Qdrant), эмбеддингов и генерации относятся к
`embedding-service`, `search-warmup-service` и `platform-service`; в этом
сервисе соответствующих сценариев нет по определению.

## Покрытие и quality gate

`pom.xml` на фазе `verify` запускает:

1. `formatter-maven-plugin:validate` — код должен быть отформатирован профилем
   `config/eclipse-java-formatter.xml` (запуск `formatter:format` — вручную);
2. `maven-checkstyle-plugin:check` — конфигурация `config/checkstyle/checkstyle.xml`
   (проверяются и тестовые исходники);
3. `jacoco:report` + `jacoco:check` — покрытие строк `LINE >= 0.50`
   (`jacoco.line.coverage.minimum`).

Покрытие считается по всем тестам модуля (модульные + интеграционные + E2E),
поэтому интеграционные тесты хранилища вносят основной вклад в покрытие
repository-слоя.

### Результаты финального прогона

| Показатель | Значение |
|------------|----------|
| Команда | `mvn -B -ntp verify` (то же, что `./mvnw` в CI) |
| Результат | `BUILD SUCCESS` |
| Тесты | **245** (`failures=0`, `errors=0`, `skipped=0`) |
| — модульные | 196 (`*Test`, без Docker) |
| — интеграционные хранилища | 42 (`*IT`, PostgreSQL 17 в Testcontainers) |
| — E2E через HTTP | 6 (`UserProjectAccessE2EIT`) |
| — smoke загрузки контекста | 1 (`UserProjectServiceApplicationTests`) |
| Покрытие строк (JaCoCo) | **86.2%** (868 / 1007); `jacoco:check` — порог LINE ≥ 50% пройден |
| Checkstyle | **0 violations** (включая тестовые исходники) |
| Форматирование | `formatter:validate` — PASS (104 файла) |
| Docker | `postgres:17.12-alpine` для Testcontainers |

Финальный прогон выполнялся в окружении репозитория; одновременно запускать
несколько `verify`/`*IT` в одном Docker Desktop не рекомендуется (общий лимит
памяти контейнеров).

## Как запускать

```bash
cd services/user-project-service

# Только модульные тесты (быстро, без Docker)
./mvnw -B -ntp test -Dtest='*Test'

# Только интеграционные тесты (нужен запущенный Docker)
./mvnw -B -ntp test -Dtest='*IT'

# Полная проверка как в CI: форматирование, Checkstyle, тесты, покрытие
./mvnw -B -ntp verify

# Переформатирование исходников (выполняется вручную, меняет файлы)
./mvnw -B -ntp formatter:format

# Только Checkstyle / только форматирование
./mvnw -B -ntp checkstyle:check
./mvnw -B -ntp formatter:validate
```

Требования: JDK 21+, Docker (для `*IT`). В CI GitHub Actions job
`user-project-service` выполняет `./mvnw -B -ntp verify` на `ubuntu-latest`
(JDK 21 temurin, Maven-кэш); Docker на GitHub-hosted runner доступен, поэтому
Testcontainers работает без дополнительной настройки.

## Правила поддержки тестов

- Новые эндпоинты сопровождаются модульным тестом сервиса и, если меняется
  хранилище, интеграционным тестом (`*IT`).
- Новые миграции обязательно проверяются на чистом PostgreSQL (профиль `test`
  применяет Liquibase с нуля).
- Тесты не должны зависеть от порядка выполнения и данных других тестов:
  `@Transactional` (откат) или уникальные значения в данных.
- Секреты, токены и API-ключи в тестах — только фиктивные значения.
