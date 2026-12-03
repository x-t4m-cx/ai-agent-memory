package com.agentmemory.user_project_service.project.dto;

import java.util.UUID;

/**
 * Краткие сведения о пользователе для вложенных представлений.
 */
public class UserSummary {

    private final UUID id;
    private final String login;

    public UserSummary(UUID id, String login) {
        this.id = id;
        this.login = login;
    }

    public UUID getId() {
        return id;
    }

    public String getLogin() {
        return login;
    }
}
