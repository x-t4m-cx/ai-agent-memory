package com.agentmemory.user_project_service.repository;

import com.agentmemory.user_project_service.entity.Role;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.support.AbstractPostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционные тесты {@link UserRepository} на реальном PostgreSQL.
 */
@Transactional
class UserRepositoryIT extends AbstractPostgresIntegrationTest {

    @Test
    void savesUserAndFindsItByLogin() {
        User saved = createUser("alice");

        entityManager.flush();
        entityManager.clear();

        Optional<User> found = userRepository.findByLogin("alice");

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(found).isPresent();
        assertThat(found.orElseThrow().getId()).isEqualTo(saved.getId());
        assertThat(found.orElseThrow().getPasswordHash()).isEqualTo(TEST_PASSWORD_HASH);
        assertThat(found.orElseThrow().getEmail()).isEqualTo("alice@example.com");
    }

    @Test
    void returnsEmptyOptionalForUnknownLogin() {
        assertThat(userRepository.findByLogin("unknown")).isEmpty();
    }

    @Test
    void reportsWhetherLoginExists() {
        assertThat(userRepository.existsByLogin("bob")).isFalse();

        createUser("bob");

        assertThat(userRepository.existsByLogin("bob")).isTrue();
        assertThat(userRepository.existsByLogin("other")).isFalse();
    }

    @Test
    void rejectsDuplicateLoginOnDatabaseLevel() {
        createUser("duplicate");

        User secondUser = new User("duplicate", TEST_PASSWORD_HASH, "Второй", "second@example.com");

        assertThatThrownBy(() -> userRepository.saveAndFlush(secondUser))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsUsersByRoleName() {
        createUserWithRole("developer-one", RoleName.DEVELOPER);
        createUserWithRole("developer-two", RoleName.DEVELOPER);
        createUserWithRole("administrator", RoleName.ADMIN);
        createUser("plain-user");

        assertThat(userRepository.findAllByRoles_Name(RoleName.DEVELOPER)).extracting(User::getLogin)
                .containsExactlyInAnyOrder("developer-one", "developer-two");
        assertThat(userRepository.findAllByRoles_Name(RoleName.ADMIN)).extracting(User::getLogin)
                .containsExactly("administrator");
    }

    @Test
    void persistsUserRoleRelations() {
        User user = createUserWithRole("role-user", RoleName.ADMIN);

        entityManager.flush();
        entityManager.clear();

        User reloaded = userRepository.findById(user.getId()).orElseThrow();

        assertThat(reloaded.getRoles()).extracting(Role::getName).containsExactly(RoleName.ADMIN);
        assertThat(reloaded.hasRole(RoleName.ADMIN)).isTrue();
        assertThat(reloaded.hasRole(RoleName.DEVELOPER)).isFalse();
    }

    @Test
    void sortsUsersByLoginAscending() {
        createUser("zeta");
        createUser("alpha");
        createUser("mike");

        assertThat(userRepository.findAllByOrderByLoginAsc()).extracting(User::getLogin).containsExactly("alpha",
                "mike", "zeta");
    }
}
