package com.agentmemory.user_project_service.project.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Представление участника проекта в ответах API.
 */
public class MemberResponse {

    private final UUID userId;
    private final String login;
    private final String fullName;
    private final Instant addedAt;

    public MemberResponse(UUID userId, String login, String fullName, Instant addedAt) {
        this.userId = userId;
        this.login = login;
        this.fullName = fullName;
        this.addedAt = addedAt;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getLogin() {
        return login;
    }

    public String getFullName() {
        return fullName;
    }

    public Instant getAddedAt() {
        return addedAt;
    }
}
