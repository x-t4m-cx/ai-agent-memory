package com.agentmemory.user_project_service.e2e;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Сквозные интеграционные тесты сервиса на реальном PostgreSQL (Testcontainers).
 *
 * <p>
 * Проверяют требования к регистрации/аутентификации, разграничению доступа пользователей и ИИ-агентов, управлению
 * проектами и жизненному циклу сессий.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class UserProjectAccessE2EIT {

    private static final String INTERNAL_API_KEY_HEADER = "X-Internal-Api-Key";
    private static final String INTERNAL_API_KEY = "test-internal-api-key";
    private static final String PASSWORD = "Str0ng!Password#2026";
    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.12-alpine")
            .withDatabaseName("user_project_db").withUsername("user_project_app").withPassword("test-password");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void shouldRegisterLoginAndManageProjectLifecycle() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminLogin = "admin-" + suffix;
        String developerLogin = "dev-" + suffix;

        String adminId = register(adminLogin, "ADMIN");
        String developerId = register(developerLogin, "DEVELOPER");
        String adminToken = login(adminLogin);
        String developerToken = login(developerLogin);

        String projectId = createProject(adminToken, "Проект " + suffix);

        mockMvc.perform(post("/api/v1/projects/{id}/members", projectId).header("Authorization", "Bearer " + adminToken)
                .contentType(JSON).content("{\"userId\":\"" + developerId + "\"}")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(developerId));

        mockMvc.perform(
                get("/api/v1/projects/{id}/members", projectId).header("Authorization", "Bearer " + developerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].login").value(developerLogin));

        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + developerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(projectId));

        mockMvc.perform(get("/api/v1/projects/{id}", projectId).header("Authorization", "Bearer " + developerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(projectId));

        // Разработчик не может выполнять административные операции над проектами.
        mockMvc.perform(post("/api/v1/projects").header("Authorization", "Bearer " + developerToken).contentType(JSON)
                .content("{\"name\":\"Запрещённый проект\"}")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/projects/{id}", projectId).header("Authorization", "Bearer " + developerToken)
                .contentType(JSON).content("{\"name\":\"Переименование\"}")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/projects/{id}", projectId).header("Authorization", "Bearer " + developerToken))
                .andExpect(status().isForbidden());

        // Администратор видит проект и может его изменить/удалить.
        mockMvc.perform(put("/api/v1/projects/{id}", projectId).header("Authorization", "Bearer " + adminToken)
                .contentType(JSON).content("{\"name\":\"Проект обновлён\",\"description\":\"Описание\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Проект обновлён"));

        // Пароль хранится только в виде Argon2id-хэша.
        String passwordHash = jdbcTemplate.queryForObject("select password_hash from users where login = ?",
                String.class, developerLogin);
        assertThat(passwordHash).startsWith("$argon2id$");
        assertThat(passwordHash).doesNotContain(PASSWORD);

        mockMvc.perform(delete("/api/v1/projects/{id}", projectId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects/{id}", projectId).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        assertThat(adminId).isNotBlank();
    }

    @Test
    void shouldIsolateProjectsAndAgentsBetweenDevelopers() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String adminLogin = "admin2-" + suffix;
        String ownerLogin = "owner-" + suffix;
        String outsiderLogin = "outsider-" + suffix;

        register(adminLogin, "ADMIN");
        String ownerId = register(ownerLogin, "DEVELOPER");
        String outsiderId = register(outsiderLogin, "DEVELOPER");
        String adminToken = login(adminLogin);
        String ownerToken = login(ownerLogin);
        String outsiderToken = login(outsiderLogin);

        String firstProjectId = createProject(adminToken, "Первый " + suffix);
        String secondProjectId = createProject(adminToken, "Второй " + suffix);
        addMember(adminToken, firstProjectId, ownerId);
        addMember(adminToken, secondProjectId, ownerId);

        // Посторонний разработчик не имеет доступа к чужому проекту.
        mockMvc.perform(get("/api/v1/projects/{id}", firstProjectId).header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                get("/api/v1/projects/{id}/members", firstProjectId).header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        // Разработчик создаёт агента и привязывает его только к доступным проектам.
        String agentBody = mockMvc
                .perform(post("/api/v1/agents").header("Authorization", "Bearer " + ownerToken).contentType(JSON)
                        .content("{\"name\":\"Агент " + suffix + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.apiKey").isNotEmpty())
                .andExpect(jsonPath("$.apiKeyPrefix").doesNotExist())
                .andExpect(jsonPath("$.agent.apiKeyPrefix").isNotEmpty()).andReturn().getResponse()
                .getContentAsString();
        JsonNode agentJson = MAPPER.readTree(agentBody);
        String agentId = agentJson.get("agent").get("id").asString();
        String apiKey = agentJson.get("apiKey").asString();
        assertThat(apiKey).hasSizeGreaterThanOrEqualTo(40);

        mockMvc.perform(post("/api/v1/projects/{projectId}/agents", secondProjectId)
                .header("Authorization", "Bearer " + ownerToken).contentType(JSON)
                .content("{\"agentId\":\"" + agentId + "\"}")).andExpect(status().isCreated());

        // Внутренний API: пользователь-участник имеет доступ, посторонний — нет.
        expectUserAccess(ownerId, firstProjectId, true);
        expectUserAccess(outsiderId, firstProjectId, false);

        // Внутренний API: агент имеет доступ только к проекту, к которому привязан.
        expectAgentAccess(apiKey, secondProjectId, true, agentId);
        expectAgentAccess(apiKey, firstProjectId, false, agentId);

        // Агент не может быть использован для доступа к проекту без привязки.
        mockMvc.perform(get("/api/v1/internal/users/{userId}/projects", ownerId).header(INTERNAL_API_KEY_HEADER,
                INTERNAL_API_KEY)).andExpect(status().isOk()).andExpect(jsonPath("$.projectIds.length()").value(2));

        // Удаление разработчика из проекта прекращает доступ его агентов к памяти проекта.
        mockMvc.perform(delete("/api/v1/projects/{projectId}/members/{userId}", secondProjectId, ownerId)
                .header("Authorization", "Bearer " + adminToken)).andExpect(status().isNoContent());

        expectUserAccess(ownerId, secondProjectId, false);
        expectAgentAccess(apiKey, secondProjectId, false, agentId);
        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get("/api/v1/projects/{projectId}/agents", secondProjectId).header("Authorization",
                "Bearer " + adminToken)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        // Агент не удалён — удалена только его привязка к проекту.
        mockMvc.perform(get("/api/v1/agents").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(agentId));
    }

    @Test
    void shouldRejectIdleAndExpiredSessions() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String login = "session-" + suffix;
        register(login, "DEVELOPER");

        String idleToken = login(login);
        shiftSession(idleToken, "last_used_at", "2 hours");
        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + idleToken))
                .andExpect(status().isUnauthorized());

        String expiredToken = login(login);
        shiftSession(expiredToken, "expires_at", "1 hour");
        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        String activeToken = login(login);
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + activeToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.login").value(login));
    }

    @Test
    void shouldLogoutRevokeSession() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String login = "logout-" + suffix;
        register(login, "DEVELOPER");
        String token = login(login);

        mockMvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/projects").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldSecureInternalApiWithServiceKey() throws Exception {
        mockMvc.perform(post("/api/v1/internal/access/users").contentType(JSON)
                .content("{\"userId\":\"" + UUID.randomUUID() + "\",\"projectId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/internal/access/users").header(INTERNAL_API_KEY_HEADER, "wrong-key")
                .contentType(JSON)
                .content("{\"userId\":\"" + UUID.randomUUID() + "\",\"projectId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(
                post("/api/v1/internal/access/users").header(INTERNAL_API_KEY_HEADER, INTERNAL_API_KEY)
                        .contentType(JSON).content("{\"userId\":\"" + UUID.randomUUID() + "\",\"projectId\":\""
                                + UUID.randomUUID() + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(false));
    }

    @Test
    void shouldRejectPublicAccessWithoutSession() throws Exception {
        mockMvc.perform(get("/api/v1/projects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    private String register(String login, String role) throws Exception {
        MvcResult result = mockMvc
                .perform(post("/api/v1/auth/register").contentType(JSON).content(
                        "{\"login\":\"" + login + "\",\"password\":\"" + PASSWORD + "\",\"role\":\"" + role + "\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.login").value(login)).andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString()).get("id").asString();
    }

    private String login(String login) throws Exception {
        MvcResult result = mockMvc
                .perform(post("/api/v1/auth/login").contentType(JSON)
                        .content("{\"login\":\"" + login + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty()).andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString()).get("token").asString();
    }

    private String createProject(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/projects").header("Authorization", "Bearer " + token)
                .contentType(JSON).content("{\"name\":\"" + name + "\"}")).andExpect(status().isCreated()).andReturn();
        return MAPPER.readTree(result.getResponse().getContentAsString()).get("id").asString();
    }

    private void addMember(String adminToken, String projectId, String userId) throws Exception {
        mockMvc.perform(
                post("/api/v1/projects/{projectId}/members", projectId).header("Authorization", "Bearer " + adminToken)
                        .contentType(JSON).content("{\"userId\":\"" + userId + "\"}"))
                .andExpect(status().isCreated());
    }

    private void expectUserAccess(String userId, String projectId, boolean allowed) throws Exception {
        mockMvc.perform(post("/api/v1/internal/access/users").header(INTERNAL_API_KEY_HEADER, INTERNAL_API_KEY)
                .contentType(JSON).content("{\"userId\":\"" + userId + "\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(allowed));
    }

    private void expectAgentAccess(String apiKey, String projectId, boolean allowed, String agentId) throws Exception {
        MvcResult result = mockMvc
                .perform(post("/api/v1/internal/access/agents").header(INTERNAL_API_KEY_HEADER, INTERNAL_API_KEY)
                        .contentType(JSON)
                        .content("{\"apiKey\":\"" + apiKey + "\",\"projectId\":\"" + projectId + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.allowed").value(allowed)).andReturn();
        JsonNode body = MAPPER.readTree(result.getResponse().getContentAsString());
        if (agentId != null) {
            assertThat(body.get("agentId").asString()).isEqualTo(agentId);
        }
    }

    private void shiftSession(String rawToken, String column, String interval) {
        String tokenHash = sha256Hex(rawToken);
        int updated = jdbcTemplate.update(
                "update user_sessions set " + column + " = now() - interval '" + interval + "' where token_hash = ?",
                tokenHash);
        assertThat(updated).isEqualTo(1);
        // Проверяем, что в БД хранится именно хэш, а не открытый токен.
        Integer plaintextRows = jdbcTemplate.queryForObject("select count(*) from user_sessions where token_hash = ?",
                Integer.class, rawToken);
        assertThat(plaintextRows).isZero();
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
