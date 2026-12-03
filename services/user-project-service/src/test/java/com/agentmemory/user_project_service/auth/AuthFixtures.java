package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.entity.Role;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

/**
 * Фабрики сущностей для модульных тестов модуля аутентификации.
 */
public final class AuthFixtures {

    /** Фиксированный момент создания пользователей в тестах. */
    public static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    /** Argon2id-подобный хэш, который возвращает мок PasswordEncoder. */
    public static final String PASSWORD_HASH = "$argon2id$v=19$m=65536,t=3,p=4$c2FsdA$aGFzaA";

    private AuthFixtures() {
    }

    /**
     * Создаёт сущность роли с указанным именем.
     *
     * @param name
     *            имя роли
     * @return роль с заполненными идентификатором и именем
     */
    public static Role role(RoleName name) {
        Role role = instantiate(Role.class);
        UUID id = name == RoleName.ADMIN ? Role.ADMIN_ROLE_ID : Role.DEVELOPER_ROLE_ID;
        ReflectionTestUtils.setField(role, "id", id);
        ReflectionTestUtils.setField(role, "name", name);
        return role;
    }

    /**
     * Создаёт пользователя с заданным логином, хэшем пароля и ролями.
     *
     * @param login
     *            логин
     * @param passwordHash
     *            хэш пароля
     * @param roles
     *            роли пользователя
     * @return пользователь с заполненными идентификатором и датой создания
     */
    public static User user(String login, String passwordHash, RoleName... roles) {
        User user = new User(login, passwordHash, "Тестовый Пользователь", login + "@example.com");
        ReflectionTestUtils.setField(user, "id", UUID.nameUUIDFromBytes(login.getBytes(StandardCharsets.UTF_8)));
        ReflectionTestUtils.setField(user, "createdAt", CREATED_AT);
        for (RoleName role : roles) {
            user.addRole(role(role));
        }
        return user;
    }

    /**
     * Отключает пользователя.
     *
     * @param user
     *            пользователь
     * @return тот же пользователь с признаком {@code enabled = false}
     */
    public static User disabled(User user) {
        ReflectionTestUtils.setField(user, "enabled", false);
        return user;
    }

    private static <T> T instantiate(Class<T> type) {
        try {
            Constructor<T> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Не удалось создать " + type.getSimpleName(), exception);
        }
    }
}
