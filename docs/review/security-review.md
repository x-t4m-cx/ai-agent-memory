# Независимое ревью безопасности и соответствия требованиям: `user-project-service`

- **Ревьюер:** `verifier` (независимый аудитор, task-5)
- **Дата ревью:** 2026-12-02; промежуточный срез кода/логов — 15:26, **финальный срез — 15:42–15:46**
  (Europe/Saratov)
- **Объект:** `services/user-project-service` (Java 21, Spring Boot 4.2, Spring Security 7.2, Hibernate 7,
  Liquibase, PostgreSQL 17, Testcontainers 2.0.5, Jackson 3)
- **Режим:** read-only. Код, тесты, pom и конфиги не изменялись; единственный созданный/изменённый файл —
  этот отчёт (`docs/review/security-review.md`).
- **Финальный вердикт:** **BLOCKER — НЕТ, HIGH — НЕТ.** Обязательный quality gate НФТ3 теперь проходит:
  полный online `mvn verify` — `BUILD SUCCESS`, 245/245 тестов, 0 ошибок Checkstyle, `jacoco:check` выполнен.
  Все найденные ранее MEDIUM/LOW-замечания закрыты в коде либо явно задокументированы как принятые риски.
  Осталось одно остаточное LOW-наблюдение (логирование конфликтов БД самим Hibernate) — не является
  уязвимостью и не блокирует приёмку.

---

## 1. Сводка severity (финальное состояние)

| Severity | Открыто | Закрыто в ходе ревью | Комментарий |
|----------|---------|----------------------|-------------|
| BLOCKER  | **0** | 1 (B-1 — красный `mvn verify`/Checkstyle) | Закрыт: `zz-final-verify-03`, 15:41–15:42, exit 0 |
| HIGH     | **0** | 0 | Уязвимостей обхода аутентификации/авторизации, утечек секретов, инъекций не найдено |
| MEDIUM   | **0** (2 принятых риска) | 3 (M-1, M-2, M-5) | M-3 (rate limiting) и M-4 (самоназначение ADMIN) задокументированы как осознанные риски MVP — `docs/architecture/user-project-service.md:241-264` |
| LOW      | **1** остаточное наблюдение | 6 (L-1…L-6) | Остаточное: Hibernate сам логирует значения конфликтов БД на WARN (см. R-1) |
| INFO     | 4 | — | Наблюдения без требования исправления |

---

## 2. Что изменилось после промежуточного среза 15:26 (аудит-трейл)

Промежуточный срез (15:24–15:26) фиксировал **BLOCKER B-1** — полный `mvn verify` падал на Checkstyle
(20 нарушений, `tmp/build-results/quality-09.log`, `BUILD FAILURE`). После этого команда внесла правки
(15:26–15:41). Ниже — независимая сверка каждого изменения по коду и артефактам, а не по отчётам.

| Было (15:26) | Стало (проверено мной) | Доказательство |
|--------------|------------------------|----------------|
| `verify` красный: 20 ошибок Checkstyle (LineLength ×3, NeedBraces ×4, UnusedImports ×1, MethodName ×12) | Checkstyle: **0 нарушений**; LineLength игнорирует строки аннотаций; `MethodName` подавлен **только** для пакета `repository` | `config/checkstyle/checkstyle.xml:7,39-42`; `config/checkstyle/suppressions.xml:12`; `target/checkstyle-result.xml` — 0 `<error>` на 103 файла |
| `removeMember` не отвязывал агентов удалённого разработчика (M-1) | Добавлен `detachAgentsOwnedBy`, удаляются привязки только агентов удалённого пользователя; покрыто unit-тестом и E2E | `project/ProjectService.java:192-211`; `ProjectServiceTest.shouldDetachAgentsOwnedByRemovedMember`; `UserProjectAccessE2EIT:182-195` |
| `detach` не проверял владельца агента (M-2) | `detach` требует ADMIN или владельца агента; документация приведена в соответствие | `agent/AgentService.java:133-145`; `AgentServiceTest:276-288`; `docs/api/user-project-service.md:350-354` |
| `AccessControlService` не учитывал `enabled` (M-5) | Учитывается `User.enabled` и `enabled` владельца агента во всех проверках доступа | `access/AccessControlService.java:68-70,88-96,107-114,123-139,141-144`; `AccessControlServiceTest` — 23 теста |
| 404-до-403 оракул существования проекта (L-1) | Доступ проверяется раньше существования: non-admin получает 403; документация совпадает | `ProjectService.requireAccessibleProject:219-224`; `AgentService.attach/detach/listProjectAgents:107-120,133-145,156-162`; `docs/architecture/...:162` |
| PII в WARN-логе обработчика (L-2) | Логируется только класс исключения | `ApiExceptionHandler.java:83-88` (комментарий + `getClass().getSimpleName()`); остаточное R-1 ниже |
| 500 вместо 405/415/404 (L-3) | Добавлены соответствующие обработчики | `ApiExceptionHandler.java:90-105` |
| CSRF/CORS без обоснования (L-4), rate limiting (M-3), самоназначение ADMIN (M-4) | Задокументированы как принятые риски MVP с рекомендациями для production | `docs/architecture/user-project-service.md:241-264` («Безопасность HTTP-слоя и принятые риски») |
| Повторный logout давал 401 (L-5) | `/auth/logout` — `permitAll`, повторный вызов идемпотентен (204) | `config/SecurityConfig.java:44-49`; `docs/api/user-project-service.md:144-149` |
| Нет лимита длины пароля при login (L-6) | `@Size(max = 128)` | `auth/dto/LoginRequest.java:15-17` |
| Токен сессии хранился в `credentials` (I-1) | В `SecurityContext` передаётся `null` | `security/SessionAuthenticationFilter.java:57-61`; тест `SessionAuthenticationFilterTest` |
| Checkstyle-подавления «пустые» (README) | README описывает единственное узкое подавление `MethodName` для `repository` | `README.md:112-117` |

---

## 3. Findings (финальное состояние)

> Открытых BLOCKER/HIGH/MEDIUM-дефектов нет. Ниже — закрытые пункты с доказательствами и остаточные
> наблюдения.

### Закрытые замечания (проверены повторно)

**RESOLVED B-1 (был BLOCKER). `mvn verify` проходит полностью.**
Полный online-прогон `tmp/build-results/zz-final-verify-03.log` (15:41:03–15:42:31, exit 0):
`BUILD SUCCESS`; `Tests run: 245, Failures: 0, Errors: 0, Skipped: 0` (стр. 304); `formatter:validate` PASS
(104 файла, 0 переформатировано, стр. 315); `You have 0 Checkstyle violations.` (стр. 321);
`All coverage checks have been met.` (стр. 330); `VERIFY_EXIT: 0` (стр. 337). Независимо перепроверено по
артефактам: `target/checkstyle-result.xml` — 0 ошибок на 103 файлах; `target/site/jacoco/jacoco.csv` —
LINE 868/1007 = **86.2%**, BRANCH 182/210 = 86.7%; сумма по 30 surefire-отчётам — 245/0/0/0.
CI выполняет ту же команду (`./mvnw -B -ntp verify`, `.github/workflows/ci.yml:141`).

**RESOLVED M-1 (был MEDIUM). Удаление участника отзывает доступ его агентов.**
`ProjectService.removeMember` после удаления участия удаляет привязки `agent_projects` для агентов, созданных
удалённым пользователем (`ProjectService.java:192-211`); чужие и «бесхозные» (owner=null) привязки не
затрагиваются (проверка `owner != null && owner.getId().equals(userId)`). Unit-тест
`ProjectServiceTest.shouldDetachAgentsOwnedByRemovedMember`; сквозной сценарий по HTTP в
`UserProjectAccessE2EIT:182-195`: после `DELETE /projects/{id}/members/{userId}` — `expectUserAccess=false`,
`expectAgentAccess=false`, агентов у проекта 0, сам агент не удалён. Документировано в
`docs/architecture/...:260-262`.

**RESOLVED M-2 (был MEDIUM). `detach` не позволяет участнику отвязать чужого агента; документация
приведена в соответствие.** `AgentService.detach:133-145` (ADMIN — любого, DEVELOPER — только своего);
тесты `AgentServiceTest.shouldAllowAdminToDetachAnyAgent`, `shouldRejectDetachOfAnotherUserAgent`;
`docs/api/user-project-service.md:352-353` и `docs/architecture/...:152` теперь описывают одно и то же
поведение.

**RESOLVED M-5 (был MEDIUM). Внутренний access-check учитывает `enabled`.**
`AccessControlService.canUserAccessProject:68-70` (отключённый пользователь → false),
`listAccessibleProjectIds:131-133` (→ пустой список), `authenticateAgent:95` и
`canAgentAccessProject:111-113` отфильтровывают агентов с отключённым владельцем
(`isOwnerEnabled:141-144`); покрыто тестами `AccessControlServiceTest` (23 теста).

**RESOLVED L-1…L-6** — см. таблицу раздела 2; каждый пункт подтверждён чтением финального кода и
актуальной документации.

### Остаточные наблюдения (не блокируют)

**R-1 (LOW, остаточное). Hibernate логирует значения конфликтов БД на WARN.**
Собственный обработчик больше не пишет PII (`ApiExceptionHandler.java:83-88`), но встроенный логгер
Hibernate при `DataIntegrityViolationException` печатает текст ошибки СУБД со значениями ключа — видно в
финальном прогоне: `org.hibernate.orm.jdbc.error ... Key (login)=(duplicate) already exists`
(`zz-final-verify-03.log:272-274`), `Key (token_hash)=(hash-duplicate)` (стр. 280-282),
`Key (api_key_hash)=(hash-duplicate-agent)` (стр. 254-256). В `login` попадает PII (логин), в
`token_hash`/`api_key_hash` — только SHA-256-хэши, не открытые секреты. Требование НФТ2 («секреты не в
логах») не нарушается, но утверждение `docs/architecture/...:263-264` («Ошибки БД не раскрывают PII»)
следует уточнить. Рекомендация (необязательно): `logging.level.org.hibernate.orm.jdbc.error: ERROR` в
`application.yaml`, либо маршрутизировать этот логгер через фильтр/маскирование. Не уязвимость.

**R-2 (INFO). LineLength не проверяет строки, начинающиеся с аннотации.**
`config/checkstyle/checkstyle.xml:39-42` — `ignorePattern ... |^\s*@.*$`. Это осознанное послабление
(длинный `@JoinTable`), задокументировано комментарием; злоупотребление ограничено только аннотациями.

**R-3 (INFO). Офлайн-прогоны `mvn -o verify` в этом окружении исторически падали не на коде**, а на резолве
плагинов (`maven-jar-plugin:3.5.1`, `maven-dependency-plugin:3.8.1` → `plexus-archiver:4.10.0` и др.,
`tmp/build-results/final-pipeline-01.log`, `lead-verify-pom-02.log`). После online-прогона артефакты
подтянуты; доказательством НФТ3 служит online-прогон `zz-final-verify-03` и CI (тоже online).

**R-4 (INFO). Флаки Testcontainers при параллельных локальных прогонах** (Docker Desktop, 7.8 ГиБ):
в 15:16–15:22 были `ContainerLaunchException` и каскад `ExceptionInInitializerError` во всех `*IT`
(`quality-05.log:196+`, старые `target/surefire-reports/*.xml`). В одиночных прогонах 15:23 и 15:41 все IT
зелёные, в CI один job — не проявляется. Тестовый код не менялся по этому поводу и не требует.

**R-5 (INFO). Перечисление логинов через 409 при регистрации** (`AuthService.java:69-71`) — неизбежное
свойство публичной регистрации; сообщение эхо-повторяет логин. Принято, задокументировано в
`docs/architecture/...` вместе с риском самоназначения ADMIN.

**R-6 (INFO). Автоматического SCA-сканирования зависимостей (CVE) нет** — в `pom.xml`/CI нет
`dependency-check`/Dependabot. Вне текущих НФТ; рекомендация на будущее.

---

## 4. Чек-лист требований (ФТ1–ФТ7, НФТ1–НФТ4) — финальные статусы

### ФТ1. Регистрация: уникальный login, пароль, роль ADMIN/DEVELOPER — **PASS**

- Валидация: `auth/dto/RegisterRequest.java:15-39` (login `^[A-Za-z0-9._-]{3,64}$`, пароль 12–128 с
  строчной/заглавной/цифрой/спецсимволом, `role` обязателен; `email`/`fullName` опциональны);
  `RegisterRequestValidationTest` — 18 тестов.
- Уникальность на уровне БД: `db/changelog/002-users-sessions-and-agent-owners.sql:6-7`
  (`login NOT NULL`, `uq_users_login`); гонка → 409 (`ApiExceptionHandler.java:83-88`).
- Роль: справочник `roles` (`db/changelog/001-initial-schema.sql:58-60`), выдача через
  `AuthService.register:72-76`; `Role.ADMIN_ROLE_ID/DEVELOPER_ROLE_ID` совпадают с сидами.
- Доказательства: `AuthServiceTest:63-137`, `LiquibaseMigrationIT.hasUniqueConstraintsForBusinessKeys:52-60`,
  `rejectsDuplicateLoginOnDatabaseLevel:85-91`, `rejectsNullLoginOnDatabaseLevel:93-98`;
  сквозная регистрация в `UserProjectAccessE2EIT:243-249`.
- Принятый риск: роль ADMIN выбирается при регистрации (M-4 → `docs/architecture/...:255-259`).

### ФТ2. Аутентификация login/password: Argon2id, неверные данные, отсутствие enumeration, disabled — **PASS**

- Argon2id: `config/SecurityConfig.java:29-34`; параметры 64 МиБ / 3 итерации / parallelism 4 / salt 16 /
  hash 32 — `config/SecurityProperties.java:76-92`.
- Единое сообщение об ошибке: `auth/AuthService.java:30,95-100`; disabled — `:99`, существующая сессия
  инвалидируется `auth/SessionService.java:92-95`.
- Защита от enumeration: фиктивный Argon2id-хэш для неизвестного логина `AuthService.java:40,53,91-96`;
  пароль disabled-пользователя всё равно проверяется (`:98-101`) — тайминг выровнен.
- Доказательства: `AuthServiceTest:169-202`, `Argon2PasswordPolicyTest` (2), `E2EIT.shouldRejectIdleAndExpiredSessions`.

### ФТ3. ADMIN — все проекты/данные, DEVELOPER — только свои; исключение IDOR — **PASS**

- `project/ProjectService.java:58-67` (список), `requireAccessibleProject:219-224` (403 до 404),
  `agent/AgentService.java:82-93` (агенты), `156-162` (агенты проекта только участнику/admin).
- Внутренний API: `access/AccessControlService.java:60-75,123-139`; эндпоинты
  `access/InternalAccessController.java:53-93`; защита `config/SecurityConfig.java:47-49`
  (`hasRole("INTERNAL")`) + `security/InternalApiKeyFilter.java` (fail-closed при пустом ключе).
- IDOR/BOLA: id из path/body всегда сверяются с principal (`ProjectService`, `AgentService.isOwner:179-182`);
  «чужой» id даёт 403/404, но не данные. Тесты: `ProjectServiceTest:115-123,217-225`,
  `AgentServiceTest:174-197,276-288`, `AccessControlServiceTest`, `E2EIT.shouldIsolateProjectsAndAgentsBetweenDevelopers:125-196`.
- Отзыв доступа при удалении участника закрыт (M-1, E2E:182-195).

### ФТ4. CRUD проектов только ADMIN — **PASS**

- `ProjectService.create/update/delete:93-135` + `requireAdmin:213-217`; сквозные проверки 403 для DEVELOPER —
  `E2EIT:97-108`; unit-тесты `ProjectServiceTest:149-201`.
- Каскад удаления проекта — `db/changelog/001-initial-schema.sql:34,52-54`;
  `ProjectRepositoryIT.deletesProjectMembersAndAgentProjectsOnProjectDelete:54-71`.

### ФТ5. DEVELOPER привязывает только своих агентов к своим проектам — **PASS**

- Attach: `AgentService.attach:107-120` — доступ к проекту + владелец агента; тесты
  `AgentServiceTest.shouldAttachOwnAgentToOwnProject`, `shouldRejectAttachToForeignProject`,
  `shouldRejectAttachingAgentOfAnotherUser`, `shouldRejectDuplicateAttach`.
- Detach: `AgentService.detach:133-145` — ADMIN или владелец; тесты
  `shouldAllowAdminToDetachAnyAgent`, `shouldRejectDetachOfAnotherUserAgent`.
- Изоляция агента: `AccessControlService.canAgentAccessProject:107-114` (активный ключ + владелец enabled +
  привязка); без привязки доступ закрыт (`E2EIT:174-176`).

### ФТ6. ADMIN добавляет/удаляет разработчиков; проверка роли DEVELOPER — **PASS**

- `ProjectService.addMember:166-179` (роль DEVELOPER обязательна, дубликат → 409),
  `removeMember:192-211` (admin, наличие участия → 404; отвязка агентов удалённого).
- Тесты: `ProjectServiceTest:227-276,300-343`; `E2EIT:83-89,182-195`.

### ФТ7. ИИ-агенты и разработчики не получают доступ к памяти чужих проектов — **PASS**

- Пользователь: членство проверяется (`AccessControlService:60-75`), admin — любой существующий проект;
  отключённый пользователь → отказ (`:68-70,131-133`).
- Агент: активный ключ + владелец enabled + привязка (`:88-114`); без привязки/с отозванным ключом/с
  отключённым владельцем — отказ. Тесты `AccessControlServiceTest` (в т.ч. revoked/disabled),
  `E2EIT:170-196`.
- Внутренний API недоступен с пользовательским Bearer-токеном: `SessionAuthenticationFilter.shouldNotFilter`
  + `SessionAuthenticationFilterTest.shouldNotProcessInternalApiPaths`, `E2EIT.shouldSecureInternalApiWithServiceKey`.

### НФТ1. Сессии ограничены по времени и неактивности; touch-throttling, cleanup, logout/revocation; нет утечек — **PASS**

- Абсолютный срок 12 ч / idle 30 мин: `SecurityProperties.java:17-27`; `SessionService.create:59-67`,
  `authenticate:77-101`; `UserSession.isActive:76-84`.
- Touch не чаще 1 мин: `SessionService.java:96-99`; тесты `SessionServiceTest:165-186`.
- Cleanup по расписанию: `SessionService.java:125-134`, `UserSessionRepository.deleteExpiredOrIdle:20-27`,
  `@EnableScheduling` (`ApplicationConfig.java:12-14`); тесты `UserSessionRepositoryIT:57-78`,
  `SessionServiceTest:231-249`.
- Logout/revocation: `AuthService.logout:112-115` → `SessionService.revoke:109-120`; повторный logout
  идемпотентен (204) — `SecurityConfig.java:44-49`, `AuthController.logout:72-76`; E2E
  `shouldLogoutRevokeSession`.
- Нет утечек: в БД SHA-256 + 12-символьный префикс (`SessionTokens.java:19,33-37,46-55`); открытый токен в
  лог не пишется; `E2EIT.shiftSession:290-300` проверяет отсутствие открытого токена в `token_hash`.

### НФТ2. Пароли невосстановимы (Argon2id 64 МиБ/3 итерации, соль); нет открытых секретов; оценка стойкости — **PASS**

- Параметры Argon2id: `SecurityProperties.java:78-92`, применяются `SecurityConfig.java:30-34`;
  фиксируются тестами `SecurityPropertiesTest.shouldProvideProductionGradeArgon2Defaults:21-30` и
  `Argon2PasswordPolicyTest` (`$argon2id$`, разные соли).
- В БД только хэши: `users.password_hash` (`001-initial-schema.sql:13`), `user_sessions.token_hash`
  (`002:12-21`), `agents.api_key_hash` (`001:44-47`); открытые значения не сохраняются
  (`SessionTokens`, `ApiKeySupport:38-56`); E2E проверяет `$argon2id$` и отсутствие пароля (`E2EIT:110-114`).
- Ответы без секретов: `auth/UserMapper.java:29-36`, `UserResponse`, `AgentResponse`,
  `access/dto/*Response`; открытый ключ — один раз в `AgentCreatedResponse`, токен — один раз в
  `LoginResponse` (`AuthController.java:59-64`).
- Логи: в `src/main` только `SessionService.java:132` (число сессий) и `ApiExceptionHandler.java:86,119`;
  паролей/токенов/ключей в них нет. Остаточный R-1 (framework-логирование хэшей/логина) — см. раздел 3.
- Конфигурация: `application.yaml:5-11,54-55` — только `${ENV:default}`, пароль БД по умолчанию пуст,
  `INTERNAL_API_KEY` по умолчанию пуст (внутренний API fail-closed); `.env.example` — заглушки;
  `.gitignore` исключает `.env`/`.env.*` (проверить закоммиченность через `git` не удалось — песочница
  блокирует `git`, см. раздел 5).
- Оценка стойкости `docs/security/password-storage.md:62-101` — арифметика перепроверена:
  `94^12 ≈ 4.8·10^23`, средний перебор `2.4·10^23`; при `10^5/с` → `2.4·10^18 с`; при
  `1 год ≈ 3.15·10^7 с` → `7.6·10^10 лет`; строки таблицы (`10^3` → `7.6·10^12`, `10^9` → `7.6·10^6`,
  `10^12` → `7.6·10^3` лет) и вывод «> 10 лет» корректны. Обоснование SHA-256 для 256-битных токенов
  (`:103-114`) корректно.

### НФТ3. Checkstyle/formatter, статический анализ, фактический проход `mvn verify` — **PASS**

- Конфигурации: `config/checkstyle/checkstyle.xml` (табы, LineLength 120, импорты, именование, фигурные
  скобки, trailing whitespace), `config/checkstyle/suppressions.xml` (единственное узкое подавление
  `MethodName` для `repository`), `config/eclipse-java-formatter.xml` + `pom.xml:138-160`
  (`formatter:validate` на verify), `pom.xml:163-192` (`checkstyle:check`, `failOnViolation=true`),
  `.github/workflows/ci.yml:117-141` (`mvnw verify`).
- Фактический результат (`tmp/build-results/zz-final-verify-03.log`, 15:41:03–15:42:31, exit 0):
  - `formatter:validate` — **PASS** (104 файла, Formatted: 0, Skipped: 104);
  - `checkstyle:check` — **PASS**, `You have 0 Checkstyle violations.` (0 ошибок на 103 файлах в
    `target/checkstyle-result.xml`);
  - `jacoco:report` + `jacoco:check` — **PASS**, `All coverage checks have been met.`;
  - `BUILD SUCCESS`, `VERIFY_EXIT: 0`.
- Замечание: офлайн-прогоны в этом окружении падали на резолве Maven-плагинов (R-3) — среда, не код;
  CI работает online, доказательство получено полным online-прогоном.

### НФТ4. Тесты для всех модулей, покрытие строк ≥ 50%, интеграционные тесты хранилища, «честность» — **PASS**

- Полный прогон: **245 тестов, failures=0, errors=0, skipped=0** (`zz-final-verify-03.log:304`; сумма по
  30 surefire-отчётам совпадает). Состав:
  - `UserProjectAccessE2EIT` — 6 (сквозные HTTP-сценарии на PostgreSQL/Testcontainers, включая изоляцию
    проектов/агентов, отзыв доступа при удалении участника, idle/absolute timeout, logout, internal key);
  - `LiquibaseMigrationIT` — 11 (миграции, состав таблиц, роли, уникальность, FK, NULL/NOT NULL, каскады,
    отказы БД);
  - repository IT: `UserRepositoryIT` 7, `UserSessionRepositoryIT` 7, `ProjectRepositoryIT` 3,
    `ProjectMemberRepositoryIT` 5, `AgentRepositoryIT` 5, `AgentProjectRepositoryIT` 4 — на реальном
    PostgreSQL 17 (`AbstractPostgresIntegrationTest.java:44-102`, образ `postgres:17.12-alpine`);
  - модульные/контроллерные: `AccessApiKeySupportTest` 6, `AccessControlServiceTest` 23,
    `AccessInternalControllerTest` 10, `AgentControllerTest` 5, `AgentServiceTest` 23, `AuthControllerTest` 8,
    `AuthServiceTest` 14, `LoginRequestValidationTest` 4, `RegisterRequestValidationTest` 18,
    `SessionServiceTest` 17, `SessionTokensTest` 6, `Argon2PasswordPolicyTest` 2,
    `SecurityPropertiesTest` 3, `ProjectControllerTest` 8, `ProjectServiceTest` 24,
    `InternalApiKeyFilterTest` 4, `RestAccessDeniedHandlerTest` 1, `RestAuthenticationEntryPointTest` 1,
    `SessionAuthenticationFilterTest` 4, `UserControllerTest` 5, `UserServiceTest` 10,
    `UserProjectServiceApplicationTests` 1.
- Покрытие: `target/site/jacoco/jacoco.csv` — **LINE 868/1007 = 86.2%** (порог 50%, `pom.xml:40,219-233`),
  BRANCH 182/210 = 86.7%; `jacoco:check` — `All coverage checks have been met.`
- «Честность» тестов: нет `@Disabled`/`@Ignore`/`assumeTrue`/`Thread.sleep` (grep по `src/test`); assert-ы
  содержательные (AssertJ/Mockito verify, коды 200/201/204/400/401/403/404/409, содержимое БД и JSON);
  изоляция — `@Transactional` на каждом IT-классе и уникальные логины/UUID в E2E; схема создаётся только
  Liquibase (`ddl-auto: validate`), проверки ограничений БД — прямым SQL.

---

## 5. Что и как проверено

**Прочитано построчно (не по чужим отчётам):** все 71 класс `src/main/java` (сервисы auth/session/user/
project/agent/access, security-фильтры, SecurityConfig/SecurityProperties/InternalApiProperties,
ApiExceptionHandler и Api*-исключения, все JPA-сущности и embedded id, все 7 репозиториев), миграции
Liquibase, `application.yaml`, `src/test/resources/application-test.yaml`, `pom.xml`,
`config/checkstyle/checkstyle.xml`, `config/checkstyle/suppressions.xml`,
`config/eclipse-java-formatter.xml`, `.github/workflows/ci.yml`, `README.md`, `docs/api`,
`docs/architecture`, `docs/security`, `docs/testing`, `.env.example`, `.gitignore`; все 32 тестовых класса
`src/test/java`.

**Проверено инструментально (финальный срез):**

- `tmp/build-results/zz-final-verify-03.log` — полный online `verify` после `formatter:format`: BUILD SUCCESS,
  exit 0, 245 тестов, 0 ошибок Checkstyle, jacoco:check met, formatter:validate PASS.
- `target/checkstyle-result.xml` — 0 `<error>` на 103 файлах (разбор XML).
- `target/site/jacoco/jacoco.csv` — пересчитаны суммы LINE/BRANCH/INSTRUCTION (86.2% / 86.7%).
- `target/surefire-reports/*.xml` — 30 отчётов, суммарно 245/0/0/0.
- История прогонов `tmp/build-results/*.log`: `quality-09` (промежуточный красный verify — B-1),
  `zz-final-verify-03` (финальный зелёный), `quality-05`/`quality-08` (флаки контейнеров того периода — R-4),
  `lead-e2e-01` (исторический провал изоляции, исправлен и перепроверен).
- grep по `src/main` на секреты/логирование; grep по `src/test` на пропуски/заглушки; проверка инъекций —
  все запросы derived/JPQL с `:param`, конкатенации SQL/JPQL нет (нативный SQL — только в тестах).

**Ограничения ревью:**

- `git status`/`git ls-files` недоступны: песочница блокирует запуск `git.exe` (named pipe). Факт
  отсутствия `.env` в индексе проверен только по `.gitignore` (`.env`, `.env.*`, `!.env.example`) и
  содержимому `.env.example` (заглушки).
- Автоматический SCA-аудит зависимостей на CVE не выполнялся (R-6).
- Независимый повторный `mvn verify` не запускался лично: финальный прогон выполнен командой в том же
  окружении, но его результат верифицирован по артефактам (`checkstyle-result.xml`, `jacoco.csv`,
  `surefire-reports`), а не только по логу.

---

## 6. Явный вывод

- **BLOCKER — НЕТ.** Ранее обнаруженный блокер B-1 (красный `mvn verify` из-за 20 нарушений Checkstyle)
  закрыт; финальный полный online-прогон `zz-final-verify-03` — `BUILD SUCCESS`, `VERIFY_EXIT: 0`,
  245/245 тестов, 0 нарушений Checkstyle, `jacoco:check` пройден (LINE 86.2%).
- **HIGH — НЕТ.** Уязвимостей обхода аутентификации/авторизации (IDOR/BOLA, эскалация ролей через
  self/ADMIN, обход internal API), утечек паролей/токенов/ключей, SQL/JPQL-инъекций, CSRF/сессионных
  дефектов не обнаружено. Модель доступа продублирована на уровне сервисов, внутренний API fail-closed,
  секреты в БД/ответах/логах приложения отсутствуют, Argon2id настроен корректно, сессии ограничены и
  отзываемы, при удалении участника доступ его агентов отзывается.
- **MEDIUM:** открытых дефектов нет. Два риска приняты осознанно и задокументированы
  (`docs/architecture/user-project-service.md:241-264`): rate limiting логина на gateway и самоназначение
  роли ADMIN при регистрации (соответствует ФТ1; для production требуется доверенный контур/bootstrap).
- **LOW:** остаточное наблюдение R-1 — Hibernate логирует значения конфликтов БД (логин — PII, остальное —
  SHA-256-хэши) на WARN; рекомендация по уровню логгера дана, на приёмку не влияет.
- **Требования:** ФТ1 PASS, ФТ2 PASS, ФТ3 PASS, ФТ4 PASS, ФТ5 PASS, ФТ6 PASS, ФТ7 PASS;
  НФТ1 PASS, НФТ2 PASS, НФТ3 PASS (подтверждено фактическим прогоном), НФТ4 PASS (245 тестов,
  LINE 86.2%, интеграционные тесты на реальном PostgreSQL/Testcontainers).

## 7. Дополнение Lead после ревью

- **R-1 закрыт.** В `application.yaml` добавлен уровень логирования
  `org.hibernate.orm.jdbc.error: ERROR`, поэтому значения конфликтов БД (логины, хэши)
  больше не попадают в WARN-логи Hibernate. Остаточных LOW-наблюдений по логированию нет.
- **Повторный финальный прогон после правки** (`zz-final-verify-04`, offline,
  15:48–15:49): `BUILD SUCCESS`, `FINAL_OFFLINE_VERIFY_EXIT: 0`, 245/245 тестов
  (failures=0, errors=0, skipped=0), 0 нарушений Checkstyle, JaCoCo LINE 86.2%
  (`All coverage checks have been met`), `formatter:validate` PASS.
  Это подтверждает воспроизводимость результата без сети на уже заполненном Maven-кэше.
- **git-гигиена:** `.dsh-write-probe.txt` удалён; `tmp/`, `target/`, `.env` исключены
  `.gitignore`; в рабочем дереве остаются только осмысленные изменения сервиса,
  конфигураций качества, CI и документации (см. `git status`).
