package com.agentmemory.user_project_service.migration;

import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.UserSession;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные тесты миграций Liquibase на чистом PostgreSQL 17.
 *
 * <p>
 * Spring-контекст запускает Liquibase при старте, Hibernate проверяет соответствие сущностей полученной схеме. Здесь
 * дополнительно фиксируются результаты миграций: состав таблиц, предзаполненные роли и ограничения целостности, на
 * которые рассчитывает приложение.
 */
@Transactional
class LiquibaseMigrationIT extends AbstractPostgresIntegrationTest {

    @Test
    void appliesAllChangesets() {
        List<String> changesetIds = jdbcTemplate.queryForList("select id from databasechangelog order by orderexecuted",
                String.class);

        assertThat(changesetIds).containsExactly("001-initial-schema", "002-users-sessions-and-agent-owners");
    }

    @Test
    void createsServiceTables() {
        List<String> tables = jdbcTemplate.queryForList("select table_name from information_schema.tables"
                + " where table_schema = 'public' and table_type = 'BASE TABLE'", String.class);

        assertThat(tables).contains("roles", "users", "user_roles", "projects", "project_members", "agents",
                "agent_projects", "user_sessions");
    }

    @Test
    void seedsSystemRoles() {
        List<String> roles = jdbcTemplate.queryForList("select name from roles order by name", String.class);

        assertThat(roles).containsExactly("ADMIN", "DEVELOPER");
    }

    @Test
    void hasUniqueConstraintsForBusinessKeys() {
        List<String> uniqueConstraints = jdbcTemplate
                .queryForList("select constraint_name from information_schema.table_constraints"
                        + " where table_schema = 'public' and constraint_type = 'UNIQUE'", String.class);

        assertThat(uniqueConstraints).contains("roles_name_key", "users_email_key", "uq_users_login",
                "user_sessions_token_hash_key", "agents_api_key_hash_key");
    }

    @Test
    void hasForeignKeysBetweenAllRelatedTables() {
        List<String> foreignKeys = jdbcTemplate
                .queryForList("select constraint_name from information_schema.table_constraints"
                        + " where table_schema = 'public' and constraint_type = 'FOREIGN KEY'", String.class);

        assertThat(foreignKeys).contains("projects_created_by_fkey", "project_members_project_id_fkey",
                "project_members_user_id_fkey", "agent_projects_agent_id_fkey", "agent_projects_project_id_fkey",
                "user_sessions_user_id_fkey", "agents_created_by_fkey");
    }

    @Test
    void hasExpectedNullabilityOfColumns() {
        assertThat(columnIsNullable("users", "login")).isFalse();
        assertThat(columnIsNullable("users", "password_hash")).isFalse();
        assertThat(columnIsNullable("users", "email")).isTrue();
        assertThat(columnIsNullable("users", "full_name")).isTrue();
        assertThat(columnIsNullable("user_sessions", "token_hash")).isFalse();
        assertThat(columnIsNullable("user_sessions", "expires_at")).isFalse();
        assertThat(columnIsNullable("agents", "api_key_hash")).isFalse();
        assertThat(columnIsNullable("agents", "created_by")).isTrue();
    }

    @Test
    void rejectsDuplicateLoginOnDatabaseLevel() {
        insertUser("migration-duplicate-login");

        assertThatThrownBy(() -> insertUser("migration-duplicate-login"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsNullLoginOnDatabaseLevel() {
        assertThatThrownBy(() -> jdbcTemplate.update("insert into users (id, login, password_hash, enabled, created_at)"
                + " values (?, null, ?, true, CURRENT_TIMESTAMP)", UUID.randomUUID(), "test-hash"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsDuplicateSessionTokenHashOnDatabaseLevel() {
        User user = createUser("migration-session-user");
        insertSession(user.getId(), "migration-duplicate-token-hash");

        assertThatThrownBy(() -> insertSession(user.getId(), "migration-duplicate-token-hash"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsProjectWithoutOwnerOnDatabaseLevel() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into projects (id, name, created_by, created_at)" + " values (?, ?, ?, CURRENT_TIMESTAMP)",
                UUID.randomUUID(), "migration-project", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cascadeDeletesSessionsAtDatabaseLevel() {
        User user = createUser("migration-cascade-user");
        userSessionRepository.saveAndFlush(new UserSession(user, "migration-cascade-token-hash", "token-prefix",
                Instant.now(), Instant.now().plusSeconds(3600)));
        UUID userId = user.getId();
        entityManager.flush();

        jdbcTemplate.update("delete from users where id = ?", userId);
        entityManager.clear();

        Integer sessionCount = jdbcTemplate.queryForObject("select count(*) from user_sessions where user_id = ?",
                Integer.class, userId);

        assertThat(sessionCount).isZero();
    }

    private boolean columnIsNullable(String tableName, String columnName) {
        String isNullable = jdbcTemplate.queryForObject(
                "select is_nullable from information_schema.columns"
                        + " where table_schema = 'public' and table_name = ? and column_name = ?",
                String.class, tableName, columnName);
        return "YES".equals(isNullable);
    }

    private void insertUser(String login) {
        jdbcTemplate.update("insert into users (id, login, password_hash, enabled, created_at)"
                + " values (?, ?, ?, true, CURRENT_TIMESTAMP)", UUID.randomUUID(), login, "test-hash");
    }

    private void insertSession(UUID userId, String tokenHash) {
        jdbcTemplate.update(
                "insert into user_sessions"
                        + " (id, user_id, token_hash, token_prefix, created_at, last_used_at, expires_at)"
                        + " values (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,"
                        + " CURRENT_TIMESTAMP + interval '1 hour')",
                UUID.randomUUID(), userId, tokenHash, "token-prefix");
    }
}
