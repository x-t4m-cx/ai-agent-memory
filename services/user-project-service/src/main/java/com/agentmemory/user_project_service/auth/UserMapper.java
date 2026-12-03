package com.agentmemory.user_project_service.auth;

import com.agentmemory.user_project_service.auth.dto.UserResponse;
import com.agentmemory.user_project_service.entity.Role;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;

import java.util.EnumSet;
import java.util.Set;

/**
 * Преобразование сущности пользователя в DTO ответа.
 *
 * <p>
 * Секретные поля (пароль, его хэш) в ответ не попадают.
 */
public final class UserMapper {

    private UserMapper() {
    }

    /**
     * Преобразует сущность пользователя в DTO.
     *
     * @param user
     *            сущность пользователя
     * @return DTO с публичными атрибутами учётной записи
     */
    public static UserResponse toResponse(User user) {
        Set<RoleName> roles = EnumSet.noneOf(RoleName.class);
        for (Role role : user.getRoles()) {
            roles.add(role.getName());
        }
        return new UserResponse(user.getId(), user.getLogin(), user.getFullName(), user.getEmail(), roles,
                user.isEnabled(), user.getCreatedAt());
    }
}
