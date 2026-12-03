# user-project-service — архитектура

## Назначение

`user-project-service` — сервис управления пользователями, проектами, участниками
проектов и ИИ-агентами. Он является единственным источником истины о правах
доступа к данным долговременной памяти: остальные сервисы платформы обращаются
к его внутреннему API, чтобы проверить, может ли пользователь или агент работать
с конкретным проектом.

Технологический стек:

- Java 21, Spring Boot 4.2 (Web MVC, Security 7.2, Data JPA / Hibernate 7);
- PostgreSQL 17, миграции Liquibase;
- Jackson 3 (`tools.jackson`) для JSON;
- Argon2id (`spring-security-crypto` + BouncyCastle) для хранения паролей.

## Компоненты

```
com.agentmemory.user_project_service
├── UserProjectServiceApplication   точка входа, @ConfigurationPropertiesScan, @EnableScheduling
├── auth/                           регистрация, вход, выход, серверные сессии
│   ├── AuthController              /api/v1/auth/**
│   ├── AuthService                 проверка пароля, user enumeration-защита
│   ├── SessionService              создание/проверка/отзыв сессий, очистка по расписанию
│   ├── SessionTokens               генерация токена, SHA-256-хэш, префикс
│   ├── UserMapper                  маппинг сущности в DTO без секретных полей
│   └── dto/                        LoginRequest, LoginResponse, RegisterRequest, UserResponse
├── user/                           UserController, UserService — чтение пользователей
├── project/                        ProjectController, ProjectService, dto/*
├── agent/                          AgentController, AgentService, dto/*
├── access/                         внутренний API проверки доступа
│   ├── InternalAccessController    /api/v1/internal/**
│   ├── AccessControlService        правила доступа пользователей и агентов
│   └── ApiKeySupport               генерация/хэширование API-ключей, constant-time сравнение
├── security/                       Spring Security-интеграция
│   ├── SecurityConfig              stateless-конфигурация (в config/)
│   ├── SessionAuthenticationFilter Bearer-токен → SecurityContext
│   ├── InternalApiKeyFilter        X-Internal-Api-Key → ROLE_INTERNAL
│   ├── AuthenticatedUser           principal с ролями, ID и логином
│   ├── RestAuthenticationEntryPoint / RestAccessDeniedHandler — 401/403 в RFC 9457
├── config/                         SecurityConfig, SecurityProperties, InternalApiProperties,
│                                   ApplicationConfig (Clock, @EnableScheduling)
├── entity/                         JPA-сущности и встраиваемые идентификаторы
├── repository/                     Spring Data JPA-репозитории
└── common/exception/               Api*Exception и ApiExceptionHandler (RFC 9457)
```

### Слои

1. **Controller** — HTTP-маппинг, валидация DTO (`jakarta.validation`), передача
   текущего пользователя из `SecurityContext` (`@AuthenticationPrincipal`).
2. **Service** — бизнес-логика и дублирование проверок прав (чтобы безопасность не
   зависела только от конфигурации веб-слоя): `AuthService`, `UserService`,
   `ProjectService`, `AgentService`, `AccessControlService`.
3. **Repository** — Spring Data JPA; состав запросов зафиксирован интеграционными
   тестами на PostgreSQL.
4. **Security-фильтры** — `SessionAuthenticationFilter` (пользовательские
   запросы), `InternalApiKeyFilter` (служебные), stateless-политика, обработчики
   401/403 в формате Problem Details.
5. **Планировщик** — `SessionService.cleanupExpiredSessions` раз в
   `app.security.session-cleanup-interval` удаляет истёкшие/отозванные/простаивающие
   сессии.

## Модель данных

Миграции: `src/main/resources/db/changelog/001-initial-schema.sql`,
`002-users-sessions-and-agent-owners.sql`; Hibernate работает в режиме
`ddl-auto: validate`, то есть схема создаётся только Liquibase.

```
roles                          users
├── id UUID PK                 ├── id UUID PK
└── name VARCHAR(32) UNIQUE    ├── login VARCHAR(64) NOT NULL UNIQUE
                               ├── email VARCHAR(255) UNIQUE (nullable, миграция 002)
users 1 ── * user_roles * ── 1 roles
                               ├── password_hash VARCHAR(255) NOT NULL
                               ├── full_name VARCHAR(255) (nullable, миграция 002)
                               ├── enabled BOOLEAN NOT NULL DEFAULT TRUE
                               └── created_at TIMESTAMPTZ NOT NULL

user_sessions
├── id UUID PK
├── user_id UUID NOT NULL FK → users (ON DELETE CASCADE)
├── token_hash VARCHAR(64) NOT NULL UNIQUE
├── token_prefix VARCHAR(12) NOT NULL
├── created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
├── last_used_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
├── expires_at TIMESTAMPTZ NOT NULL
└── revoked_at TIMESTAMPTZ (nullable)

projects                                   project_members
├── id UUID PK                             ├── project_id UUID FK → projects (ON DELETE CASCADE)
├── name VARCHAR(255) NOT NULL             ├── user_id UUID FK → users (ON DELETE CASCADE)
├── description TEXT                       ├── created_at TIMESTAMPTZ NOT NULL
├── created_by UUID NOT NULL FK → users    └── PK (project_id, user_id)
├── created_at TIMESTAMPTZ NOT NULL
└── 1 ── * project_members, agent_projects

agents                                     agent_projects
├── id UUID PK                             ├── agent_id UUID FK → agents (ON DELETE CASCADE)
├── name VARCHAR(255) NOT NULL             ├── project_id UUID FK → projects (ON DELETE CASCADE)
├── description TEXT                       ├── created_at TIMESTAMPTZ NOT NULL
├── api_key_hash VARCHAR(64) NOT NULL UNIQUE └── PK (agent_id, project_id)
├── api_key_prefix VARCHAR(12) NOT NULL
├── api_key_created_at TIMESTAMPTZ NOT NULL
├── api_key_revoked_at TIMESTAMPTZ (nullable)
├── created_by UUID FK → users (nullable, миграция 002)
├── created_at TIMESTAMPTZ NOT NULL
└── 1 ── * agent_projects
```

Индексы: `idx_project_members_user_id`, `idx_agent_projects_project_id`,
`idx_user_sessions_user_id`, `idx_user_sessions_expires_at`,
`idx_user_sessions_last_used_at`, `idx_agents_created_by`, `idx_projects_created_by`.

Связи JPA:

- `User` ↔ `Role` — `@ManyToMany` через `user_roles`;
- `UserSession` → `User` — `@ManyToOne`;
- `Project` → `User` (`createdBy`) — `@ManyToOne`; `Project.members` и
  `Project.agents` — `@OneToMany` с `cascade = ALL, orphanRemoval`;
- `ProjectMember` — `@EmbeddedId` (`ProjectMemberId`) + `@MapsId`;
- `AgentProject` — `@EmbeddedId` (`AgentProjectId`) + `@MapsId`;
- `Agent` → `User` (`createdBy`) — `@ManyToOne` (nullable: агент без владельца
  допустим на уровне БД, но через API владелец всегда проставляется).

Секреты в БД:

- `users.password_hash` — Argon2id-хэш (64 МиБ, 3 итерации, parallelism 4,
  salt 16 байт, hash 32 байта);
- `user_sessions.token_hash` — SHA-256 открытого токена; открытый токен не хранится;
- `agents.api_key_hash` — SHA-256 открытого API-ключа; открытый ключ не хранится.

## Матрица доступа

Роли: `ADMIN`, `DEVELOPER` (таблица `roles` заполняется миграцией), служебная
роль `INTERNAL` существует только в памяти (выдаётся `InternalApiKeyFilter`).

| Операция                                            | ADMIN | DEVELOPER        | INTERNAL |
|-----------------------------------------------------|-------|------------------|----------|
| Регистрация / вход                                  | без аутентификации | без аутентификации | — |
| `GET /auth/me`, `POST /auth/logout`                 | да    | да               | —        |
| `GET /users`, `GET /users/{id}`                     | да    | только своя карточка | —    |
| `GET /projects`                                     | все   | только своё участие | —     |
| `GET /projects/{id}`, `/members`, `/agents`         | все   | только своё участие | —     |
| `POST/PUT/DELETE /projects`, управление участниками  | да    | нет (403)        | —        |
| `POST /agents`                                      | да    | да               | —        |
| `GET /agents`                                       | все   | только созданные им | —     |
| `POST /projects/{id}/agents`                        | любого агента | только своего агента к своему проекту | — |
| `DELETE /projects/{id}/agents/{agentId}`            | да    | своего агента в своём проекте | — |
| `/api/v1/internal/**`                               | —     | —                | да       |
| `/actuator/health`, `/actuator/info`                | публично | публично      | публично |

Правила проверки:

- `ADMIN` — доступ ко всем проектам и агентам;
- `DEVELOPER` — проекты только по участию (`project_members`), агенты только
  созданные им (`agents.created_by`);
- пользователь без подходящей роли получает `403`;
- пользователь, не являющийся участником проекта, получает `403` (а не `404`),
  чтобы не раскрывать существование проекта;
- внутренний API не принимает пользовательские Bearer-токены — только
  `X-Internal-Api-Key`.

## Жизненный цикл сессии

```
login ──► SessionService.create
          ├─ 32 случайных байта SecureRandom → base64url
          ├─ SHA-256(rawToken) → token_hash
          ├─ prefix(rawToken, 12) → token_prefix
          ├─ expires_at = now + absolute timeout (12 ч)
          └─ last_used_at = now

запрос ──► SessionAuthenticationFilter
          ├─ Authorization: Bearer <token>
          ├─ findByTokenHash(SHA-256(token))
          ├─ isActive(now, idleTimeout):
          │    revoked_at == null
          │    now < expires_at
          │    last_used_at + idleTimeout >= now
          ├─ user.enabled == true
          ├─ touch(last_used_at) не чаще session-touch-interval (1 мин)
          └─ SecurityContext ← AuthenticatedUser(id, login, roles)

logout ──► SessionService.revoke → revoked_at = now (идемпотентно)
cleanup ─► deleteExpiredOrIdle(now, now - idleTimeout) по расписанию
```

Параметры (`SecurityProperties`, префикс `app.security`):

| Свойство                          | Переменная окружения       | По умолчанию |
|-----------------------------------|----------------------------|--------------|
| `session-idle-timeout`            | `SESSION_IDLE_TIMEOUT`     | 30m          |
| `session-absolute-timeout`        | `SESSION_ABSOLUTE_TIMEOUT` | 12h          |
| `session-touch-interval`          | `SESSION_TOUCH_INTERVAL`   | 1m           |
| `session-cleanup-interval`        | — (свойство `app.security`) | 300000 мс   |
| `token-prefix-length`             | —                          | 12           |
| `argon2.memory-kb`                | —                          | 65536        |
| `argon2.iterations`               | —                          | 3            |
| `argon2.parallelism`              | —                          | 4            |
| `argon2.salt-length`              | —                          | 16           |
| `argon2.hash-length`              | —                          | 32           |

## Внутренний API

`/api/v1/internal/**` предназначен для межсервисного взаимодействия и защищён
общим секретом `X-Internal-Api-Key` (`app.internal.api-key`). Секрет сравнивается
за постоянное время; если он не настроен, API отвечает `401`.

| Метод и путь                                       | Назначение                                  |
|----------------------------------------------------|---------------------------------------------|
| `POST /access/users`                               | доступ пользователя к проекту               |
| `POST /access/agents`                              | доступ агента по API-ключу к проекту        |
| `GET /users/{userId}/projects`                     | список доступных пользователю проектов      |
| `POST /agents/authenticate`                        | аутентификация агента, список его проектов  |
| `POST /sessions/introspect`                        | проверка активности пользовательской сессии |

Ответы не содержат паролей, хэшей и открытых API-ключей.

## Конфигурация и профили

- `application.yaml` — рабочие значения; БД задаётся `DB_URL`/`DB_USERNAME`/
  `USER_PROJECT_DB_PASSWORD`, порт — `SERVER_PORT` (по умолчанию 8081).
- Профиль `test` (`src/test/resources/application-test.yaml`) снижает параметры
  Argon2id (16 МиБ, 2 итерации) и задаёт тестовый `app.internal.api-key`.
  Интеграционные тесты подключают PostgreSQL 17 через Testcontainers.

## Надёжность и наблюдаемость

- Actuator: `/actuator/health` (включая probes), `/actuator/info`.
- Логирование: `INFO` для пакета сервиса, `WARN` для Spring Security; пароли,
  токены и API-ключи не логируются.
- Graceful shutdown (`server.shutdown: graceful`).
- Ограничения целостности продублированы на уровне БД (уникальность логина,
  `token_hash`, `api_key_hash`, внешние ключи с каскадным удалением), поэтому
  приложение корректно работает и при конкурентных запросах.

## Безопасность HTTP-слоя и принятые риски

- **CSRF отключён осознанно.** Аутентификация stateless: клиент передаёт
  `Authorization: Bearer <session-token>`, cookie не используются, поэтому
  классическая CSRF-атака через автоматическую отправку cookie невозможна.
  Эндпоинты изменения состояния не принимают cookie-аутентификацию.
- **CORS.** Сервис не публикует браузерных CORS-заголовков и рассчитан на работу
  за API Gateway, который терминирует CORS-политику для `admin-web` и
  `developer-web`. Прямые браузерные запросы к сервису не предполагаются.
- **Rate limiting логина — принятый риск уровня MVP.** Ограничение частоты
  попыток `POST /api/v1/auth/login` (и защита от credential stuffing/DoS)
  выполняется на Gateway/ingress либо внешним rate limiter; в самом сервисе
  стоимость попытки ограничена Argon2id (64 МиБ × 3 итерации). Для production
  рекомендуется включить throttling на gateway и мониторинг неуспешных входов.
- **Самоназначение роли ADMIN при регистрации — требование ФТ1.** Публичная
  регистрация допускает выбор роли ADMIN/DEVELOPER, поэтому в production
  регистрация должна быть ограничена доверенным контуром (сеть/VPN), либо
  выдачу ADMIN следует перенести в bootstrap-скрипт/ADMIN-only эндпоинт.
  Это осознанное продуктовое решение, зафиксированное в документации.
- **Жизненный цикл агентов.** Агент принадлежит создавшему его пользователю.
  При удалении разработчика из проекта администратором привязки его агентов к
  этому проекту удаляются, поэтому доступ к памяти проекта прекращается.
- **Ошибки БД не раскрывают PII.** Обработчик конфликтов целостности логирует
  только тип исключения, без значений уникальных полей.
