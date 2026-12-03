package com.agentmemory.user_project_service.auth.dto;

import com.agentmemory.user_project_service.entity.enums.RoleName;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Ответ с данными пользователя.
 *
 * <p>
 * Не содержит пароль или его хэш: наружу отдаются только публичные атрибуты учётной записи.
 */
public class UserResponse {

    private UUID id;
    private String login;
    private String fullName;
    private String email;
    private Set<RoleName> roles;
    private boolean enabled;
    private Instant createdAt;

    public UserResponse() {
    }

    public UserResponse(UUID id, String login, String fullName, String email, Set<RoleName> roles, boolean enabled,
            Instant createdAt) {
        this.id = id;
        this.login = login;
        this.fullName = fullName;
        this.email = email;
        this.roles = roles;
        this.enabled = enabled;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getLogin() {
        return login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Set<RoleName> getRoles() {
        return roles;
    }

    public void setRoles(Set<RoleName> roles) {
        this.roles = roles;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
