# user-project-service — API

Сервис управляет пользователями, проектами, участниками проектов и ИИ-агентами,
а также предоставляет внутренний API проверки доступа для остальных сервисов
платформы.

- Базовый URL локального запуска: `http://localhost:8081`
- Формат обмена: JSON (`application/json`, ошибки — `application/problem+json`)
- Кодировка: UTF-8
- Аутентификация пользовательских запросов: `Authorization: Bearer <session-token>`
- Аутентификация служебных запросов: `X-Internal-Api-Key: <secret>`

## Жизненный цикл сессии

1. `POST /api/v1/auth/register` создаёт пользователя с ролью `ADMIN` или `DEVELOPER`.
2. `POST /api/v1/auth/login` проверяет пароль и создаёт серверную сессию.
   В ответе возвращается открытый токен (base64url, 32 случайных байта) —
   единственный раз, когда он виден клиенту.
3. Клиент передаёт токен в заголовке `Authorization: Bearer <token>`.
4. Сервер хранит только SHA-256-хэш токена и его 12-символьный префикс.
5. Сессия завершается по одному из условий:
   - прошёл абсолютный срок жизни (`SESSION_ABSOLUTE_TIMEOUT`, по умолчанию 12 ч);
   - прошёл период неактивности (`SESSION_IDLE_TIMEOUT`, по умолчанию 30 мин);
   - сессия отозвана через `POST /api/v1/auth/logout`;
   - пользователь отключён (`enabled = false`).
6. Время последней активности обновляется не чаще `SESSION_TOUCH_INTERVAL`
   (по умолчанию 1 мин), чтобы не перегружать базу данных.
7. Истёкшие и отозванные сессии периодически удаляются планировщиком
   (`app.security.session-cleanup-interval`, по умолчанию 300000 мс).

## Формат ошибок (RFC 9457)

Все ошибки возвращаются как `ProblemDetail`:

```json
{
  "type": "about:blank",
  "title": "Некорректный запрос",
  "status": 400,
  "detail": "Запрос содержит некорректные поля",
  "errors": {
    "password": "Пароль должен содержать от 12 до 128 символов, строчную и заглавную буквы, цифру и специальный символ"
  }
}
```

| Поле     | Назначение                                                       |
|----------|------------------------------------------------------------------|
| `type`   | URI типа проблемы (по умолчанию `about:blank`)                   |
| `title`  | Краткое описание класса ошибки                                   |
| `status` | HTTP-код                                                         |
| `detail` | Понятное человеку описание                                       |
| `errors` | Только для ошибок валидации: поле → сообщение                    |
| `path`   | Только для 401/403 от security-фильтров: запрошенный путь        |

Коды ответов:

| Код | Когда возвращается                                                       |
|-----|--------------------------------------------------------------------------|
| 400 | Некорректное тело/параметры, нарушение валидации, неизвестная роль        |
| 401 | Нет/недействительный токен сессии или служебный ключ                     |
| 403 | Недостаточно прав (роль, участие в проекте, чужой агент)                 |
| 404 | Проект/пользователь/агент/участник/привязка не найдены                   |
| 409 | Конфликт: занятый логин, уже существующее участие или привязка            |
| 500 | Непредвиденная ошибка (детали не раскрываются)                           |

## Аутентификация (`/api/v1/auth`)

### POST /api/v1/auth/register

Регистрация. Доступ без аутентификации.

Тело запроса:

```json
{
  "login": "jdoe",
  "password": "S3cure_Password!",
  "role": "DEVELOPER",
  "fullName": "John Doe",
  "email": "jdoe@example.com"
}
```

Ограничения: `login` — `^[A-Za-z0-9._-]{3,64}$`; `password` — 12–128 символов,
строчная и заглавная буквы, цифра и специальный символ; `role` — `ADMIN` или
`DEVELOPER`; `fullName` и `email` необязательны (до 255 символов, `email`
проверяется как адрес электронной почты).

Ответ `201 Created` — созданный пользователь (см. `UserResponse`):

```json
{
  "id": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11",
  "login": "jdoe",
  "fullName": "John Doe",
  "email": "jdoe@example.com",
  "roles": ["DEVELOPER"],
  "enabled": true,
  "createdAt": "2026-12-02T10:00:00Z"
}
```

Ошибки: `400` — валидация или роль не настроена; `409` — логин занят.

### POST /api/v1/auth/login

Вход по логину и паролю. Доступ без аутентификации. Время ответа выравнивается
для неизвестного логина (проверка по фиктивному Argon2id-хэшу), поэтому по
задержке нельзя определить существование пользователя.

Тело запроса:

```json
{
  "login": "jdoe",
  "password": "S3cure_Password!"
}
```

Ответ `200 OK`:

```json
{
  "token": "4Yx1r6dY0m3aJcGk6fWzS2fT9u1kq0dQ8o3q6dYx1r6",
  "tokenType": "Bearer",
  "expiresAt": "2026-12-02T22:00:00Z",
  "idleTimeoutSeconds": 1800,
  "user": {
    "id": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11",
    "login": "jdoe",
    "fullName": "John Doe",
    "email": "jdoe@example.com",
    "roles": ["DEVELOPER"],
    "enabled": true,
    "createdAt": "2026-12-02T10:00:00Z"
  }
}
```

Ошибки: `401` — неверный логин или пароль, либо пользователь отключён
(сообщение всегда «Неверный логин или пароль»).

### POST /api/v1/auth/logout

Отзывает текущую сессию. Требует `Authorization: Bearer <token>`. Повторный
вызов идемпотентен.

Ответ `204 No Content`.

### GET /api/v1/auth/me

Возвращает данные текущего пользователя. Требует Bearer-токен.

Ответ `200 OK` — `UserResponse`. Ошибки: `401` — сессия отсутствует/недействительна.

## Пользователи (`/api/v1/users`)

### GET /api/v1/users?role=DEVELOPER

Список пользователей, отсортированный по логину. Только роль `ADMIN`
(`@PreAuthorize("hasRole('ADMIN')")`).

Параметр `role` необязателен: `ADMIN` или `DEVELOPER` (регистр не важен).

Ответ `200 OK` — массив `UserResponse`. Ошибки: `400` — недопустимая роль; `403`.

### GET /api/v1/users/{id}

Карточка пользователя: доступна администратору или самому пользователю.

Ответ `200 OK` — `UserResponse`. Ошибки: `403` — чужая карточка; `404` — нет
пользователя.

## Проекты (`/api/v1/projects`)

Правила доступа:

- `ADMIN` видит и изменяет все проекты;
- `DEVELOPER` видит только проекты, в которых он участник;
- создание/изменение/удаление проектов и управление участниками — только `ADMIN`.

### GET /api/v1/projects

Список доступных проектов, отсортированный по дате создания (новые первыми).

Ответ `200 OK`:

```json
[
  {
    "id": "7b1e1f5a-3c4d-4a1b-9d2e-6f7a8b9c0d1e",
    "name": "Memory Platform",
    "description": "Долговременная память агентов",
    "createdBy": {
      "id": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11",
      "login": "jdoe"
    },
    "createdAt": "2026-12-01T09:00:00Z",
    "memberCount": 3,
    "agentCount": 1
  }
]
```

### POST /api/v1/projects

Создание проекта. Только `ADMIN`.

Тело запроса:

```json
{
  "name": "Memory Platform",
  "description": "Долговременная память агентов"
}
```

`name` — 2–120 символов, обязательно; `description` — до 2000 символов.

Ответ `201 Created` — `ProjectResponse`. Ошибки: `400`, `403`.

### GET /api/v1/projects/{projectId}

Проект доступен администратору или участнику проекта.

Ответ `200 OK` — `ProjectResponse`. Ошибки: `403` — нет доступа; `404` — нет проекта.

### PUT /api/v1/projects/{projectId}

Обновление названия и описания. Только `ADMIN`. Тело — как у `POST`.

Ответ `200 OK` — `ProjectResponse`. Ошибки: `400`, `403`, `404`.

### DELETE /api/v1/projects/{projectId}

Удаление проекта вместе с участниками и привязками агентов
(`ON DELETE CASCADE`). Только `ADMIN`.

Ответ `204 No Content`. Ошибки: `403`, `404`.

### GET /api/v1/projects/{projectId}/members

Список участников, отсортированный по логину. Администратор или участник проекта.

Ответ `200 OK`:

```json
[
  {
    "userId": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11",
    "login": "jdoe",
    "fullName": "John Doe",
    "addedAt": "2026-12-01T09:05:00Z"
  }
]
```

Ошибки: `403`, `404`.

### POST /api/v1/projects/{projectId}/members

Добавление участника. Только `ADMIN`. Добавляемый пользователь обязан иметь роль
`DEVELOPER`.

Тело запроса:

```json
{
  "userId": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11"
}
```

Ответ `201 Created` — `MemberResponse`. Ошибки: `400` — пользователь без роли
`DEVELOPER`; `403`; `404` — нет проекта/пользователя; `409` — уже участник.

### DELETE /api/v1/projects/{projectId}/members/{userId}

Удаление участника. Только `ADMIN`.

Ответ `204 No Content`. Ошибки: `403`; `404` — нет проекта или участия.

## ИИ-агенты (`/api/v1`)

### POST /api/v1/agents

Создание агента и генерация API-ключа. Доступно `ADMIN` и `DEVELOPER`; владельцем
становится текущий пользователь.

Тело запроса:

```json
{
  "name": "search-agent",
  "description": "Агент поиска по памяти"
}
```

`name` — 2–120 символов, обязательно; `description` — до 1000 символов.

Ответ `201 Created` — ключ возвращается **единственный раз**:

```json
{
  "agent": {
    "id": "c2d3e4f5-a6b7-4c8d-9e0f-1a2b3c4d5e6f",
    "name": "search-agent",
    "description": "Агент поиска по памяти",
    "apiKeyPrefix": "4Yx1r6dY0m3a",
    "apiKeyCreatedAt": "2026-12-02T10:10:00Z",
    "createdAt": "2026-12-02T10:10:00Z",
    "ownerId": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11"
  },
  "apiKey": "4Yx1r6dY0m3aJcGk6fWzS2fT9u1kq0dQ8o3q6dYx1r6"
}
```

В базе данных хранятся только SHA-256-хэш ключа и его 12-символьный префикс.

Ошибки: `400`, `403`.

### GET /api/v1/agents

Список агентов: администратору — все, разработчику — только созданные им.
Результат отсортирован по имени агента.

Ответ `200 OK` — массив `AgentResponse`. Ошибки: `403`.

### GET /api/v1/projects/{projectId}/agents

Агенты, привязанные к проекту, отсортированные по имени. Администратор или
участник проекта. Ответ `200 OK` — массив `AgentResponse`. Ошибки: `403`, `404`.

### POST /api/v1/projects/{projectId}/agents

Привязка агента к проекту. Администратор может привязать любого агента,
разработчик — только созданного им самим и только к доступному проекту.

Тело запроса:

```json
{
  "agentId": "c2d3e4f5-a6b7-4c8d-9e0f-1a2b3c4d5e6f"
}
```

Ответ `201 Created` — `AgentResponse`. Ошибки: `403` — нет доступа к проекту или
агент чужой; `404` — нет проекта/агента; `409` — агент уже привязан.

### DELETE /api/v1/projects/{projectId}/agents/{agentId}

Отвязка агента. Администратор может отвязать любого агента, разработчик — только
созданного им самим и только от доступного проекта (участник проекта).

Ответ `204 No Content`. Ошибки: `403` — нет доступа к проекту или агент создан
другим пользователем; `404` — нет проекта или привязки.

## Внутренний API (`/api/v1/internal`)

Предназначен для вызовов другими микросервисами. Требуется заголовок
`X-Internal-Api-Key` со значением `INTERNAL_API_KEY`. Сравнение ключа выполняется
за постоянное время. Если `INTERNAL_API_KEY` не задан, внутренний API отключён и
всегда отвечает `401`. Bearer-токены пользователей на этот API не действуют.

### POST /api/v1/internal/access/users

Проверка доступа пользователя к проекту.

```json
{
  "userId": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11",
  "projectId": "7b1e1f5a-3c4d-4a1b-9d2e-6f7a8b9c0d1e"
}
```

Ответ `200 OK`: `{ "allowed": true }`. Администратору доступен любой
существующий проект, разработчику — только проект его участия.

### POST /api/v1/internal/access/agents

Проверка доступа ИИ-агента по открытому API-ключу.

```json
{
  "apiKey": "4Yx1r6dY0m3aJcGk6fWzS2fT9u1kq0dQ8o3q6dYx1r6",
  "projectId": "7b1e1f5a-3c4d-4a1b-9d2e-6f7a8b9c0d1e"
}
```

Ответ `200 OK`:

```json
{
  "allowed": true,
  "agentId": "c2d3e4f5-a6b7-4c8d-9e0f-1a2b3c4d5e6f"
}
```

Для неизвестного или отозванного ключа: `{ "allowed": false, "agentId": null }`.

### GET /api/v1/internal/users/{userId}/projects

Идентификаторы проектов, доступных пользователю.

Ответ `200 OK`: `{ "projectIds": ["7b1e1f5a-3c4d-4a1b-9d2e-6f7a8b9c0d1e"] }`.

### POST /api/v1/internal/agents/authenticate

Аутентификация агента по API-ключу.

```json
{
  "apiKey": "4Yx1r6dY0m3aJcGk6fWzS2fT9u1kq0dQ8o3q6dYx1r6"
}
```

Ответ `200 OK`:

```json
{
  "active": true,
  "agentId": "c2d3e4f5-a6b7-4c8d-9e0f-1a2b3c4d5e6f",
  "name": "search-agent",
  "projectIds": ["7b1e1f5a-3c4d-4a1b-9d2e-6f7a8b9c0d1e"]
}
```

Для неактивного ключа: `{ "active": false, "agentId": null, "name": null, "projectIds": [] }`.

### POST /api/v1/internal/sessions/introspect

Проверка активности пользовательской сессии.

```json
{
  "token": "4Yx1r6dY0m3aJcGk6fWzS2fT9u1kq0dQ8o3q6dYx1r6"
}
```

Ответ `200 OK`:

```json
{
  "active": true,
  "userId": "0f3c1f9e-6e6a-4b8f-a8f0-3a7f7d9c2a11",
  "login": "jdoe",
  "roles": ["DEVELOPER"]
}
```

Для неизвестной/истёкшей/отозванной сессии:
`{ "active": false, "userId": null, "login": null, "roles": [] }`.

## Служебные эндпоинты

- `GET /actuator/health` — проверка работоспособности (публично, включая
  `liveness`/`readiness`).
- `GET /actuator/info` — публичная информация о сервисе.

## Примеры curl

```bash
# Регистрация администратора
curl -s -X POST http://localhost:8081/api/v1/auth/register \
  -H 'Content-Type: application/json' \
  -d '{"login":"admin","password":"S3cure_Password!","role":"ADMIN","fullName":"Admin"}'

# Вход и сохранение токена
TOKEN=$(curl -s -X POST http://localhost:8081/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"login":"admin","password":"S3cure_Password!"}' | jq -r .token)

# Текущий пользователь
curl -s http://localhost:8081/api/v1/auth/me -H "Authorization: Bearer $TOKEN"

# Создание проекта
PROJECT_ID=$(curl -s -X POST http://localhost:8081/api/v1/projects \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Memory Platform","description":"Память агентов"}' | jq -r .id)

# Создание агента (ключ показывается один раз)
curl -s -X POST http://localhost:8081/api/v1/agents \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"search-agent"}'

# Внутренняя проверка доступа
curl -s -X POST http://localhost:8081/api/v1/internal/access/users \
  -H "X-Internal-Api-Key: $INTERNAL_API_KEY" -H 'Content-Type: application/json' \
  -d "{\"userId\":\"$USER_ID\",\"projectId\":\"$PROJECT_ID\"}"

# Выход
curl -s -o /dev/null -w '%{http_code}\n' -X POST http://localhost:8081/api/v1/auth/logout \
  -H "Authorization: Bearer $TOKEN"
```
