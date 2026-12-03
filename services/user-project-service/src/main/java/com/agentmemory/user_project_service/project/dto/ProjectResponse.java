package com.agentmemory.user_project_service.project.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Представление проекта в ответах API.
 */
public class ProjectResponse {

    private final UUID id;
    private final String name;
    private final String description;
    private final UserSummary createdBy;
    private final Instant createdAt;
    private final long memberCount;
    private final long agentCount;

    public ProjectResponse(UUID id, String name, String description, UserSummary createdBy, Instant createdAt,
            long memberCount, long agentCount) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.memberCount = memberCount;
        this.agentCount = agentCount;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public UserSummary getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getMemberCount() {
        return memberCount;
    }

    public long getAgentCount() {
        return agentCount;
    }
}
