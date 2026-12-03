package com.agentmemory.user_project_service.support;

import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.Role;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.RoleRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.repository.UserSessionRepository;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Базовый класс интеграционных тестов хранилища.
 *
 * <p>
 * Поднимает настоящий PostgreSQL 17 в Docker (Testcontainers) и подключает к нему Spring-контекст с профилем
 * {@code test}: Liquibase применяет миграции, Hibernate проверяет соответствие сущностей схеме БД. Контейнер один на
 * всю JVM: статическое поле наследуется всеми тестовыми классами, поэтому база поднимается один раз.
 *
 * <p>
 * Контейнер запускается в статическом блоке, а не через JUnit-расширение {@code @Testcontainers}/{@code @Container}: в
 * Testcontainers 2.0.5 расширение пересоздаёт статический контейнер при переходе к каждому следующему тестовому классу,
 * из-за чего кэшированный Spring-контекст начинает ссылаться на уже остановленную базу. Явный запуск гарантирует одну
 * базу и один контекст на весь тестовый прогон; остановку контейнера при завершении JVM выполняет Testcontainers
 * (Ryuk).
 *
 * <p>
 * Тестовые классы должны быть помечены {@code @Transactional}, чтобы каждый тест откатывался и не влиял на соседние
 * сценарии.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractPostgresIntegrationTest {

    /** Образ PostgreSQL зафиксирован, чтобы тесты были воспроизводимы. */
    protected static final String POSTGRES_IMAGE = "postgres:17.12-alpine";

    /** Тестовое имя базы и учётной записи: используется только внутри контейнера. */
    protected static final String TEST_DATABASE = "user_project_db";

    protected static final String TEST_DATABASE_USER = "user_project_app";

    protected static final String TEST_DATABASE_PASSWORD = "test_user_project_password";

    /** Пароль-заглушка: интеграционные тесты хранилища не проверяют Argon2id. */
    protected static final String TEST_PASSWORD_HASH = "$argon2id$v=19$m=16384,t=2,p=4$test-salt$test-hash";

    protected static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer(
            DockerImageName.parse(POSTGRES_IMAGE)).withDatabaseName(TEST_DATABASE).withUsername(TEST_DATABASE_USER)
            .withPassword(TEST_DATABASE_PASSWORD);

    static {
        POSTGRESQL.start();
    }

    @Autowired
    protected UserRepository userRepository;

    @Autowired
    protected RoleRepository roleRepository;

    @Autowired
    protected UserSessionRepository userSessionRepository;

    @Autowired
    protected ProjectRepository projectRepository;

    @Autowired
    protected ProjectMemberRepository projectMemberRepository;

    @Autowired
    protected AgentRepository agentRepository;

    @Autowired
    protected AgentProjectRepository agentProjectRepository;

    @Autowired
    protected EntityManager entityManager;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void registerDataSourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRESQL::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRESQL::getUsername);
        registry.add("spring.datasource.password", POSTGRESQL::getPassword);
        registry.add("spring.datasource.driver-class-name", POSTGRESQL::getDriverClassName);
    }

    /** Создаёт и сохраняет пользователя без ролей. */
    protected User createUser(String login) {
        User user = new User(login, TEST_PASSWORD_HASH, "Пользователь " + login, login + "@example.com");
        return userRepository.saveAndFlush(user);
    }

    /** Создаёт и сохраняет пользователя с указанной ролью. */
    protected User createUserWithRole(String login, RoleName roleName) {
        User user = new User(login, TEST_PASSWORD_HASH, "Пользователь " + login, login + "@example.com");
        user.addRole(role(roleName));
        return userRepository.saveAndFlush(user);
    }

    /** Возвращает предзаполненную миграциями роль. */
    protected Role role(RoleName roleName) {
        return roleRepository.findByName(roleName)
                .orElseThrow(() -> new IllegalStateException("Роль не создана миграцией: " + roleName));
    }

    /** Создаёт и сохраняет проект указанного владельца. */
    protected Project createProject(User owner, String name) {
        return projectRepository.saveAndFlush(new Project(name, "Описание проекта " + name, owner));
    }

    /** Создаёт и сохраняет ИИ-агента указанного владельца. */
    protected Agent createAgent(User owner, String name, String apiKeyHash) {
        Agent agent = new Agent(name, "Описание агента " + name, apiKeyHash, "key-prefix", owner);
        return agentRepository.saveAndFlush(agent);
    }
}
