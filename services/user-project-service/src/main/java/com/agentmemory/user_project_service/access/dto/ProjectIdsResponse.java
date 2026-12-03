package com.agentmemory.user_project_service.access.dto;

import java.util.List;
import java.util.UUID;

/**
 * Ответ внутреннего API со списком доступных пользователю проектов.
 */
public class ProjectIdsResponse {

    private final List<UUID> projectIds;

    public ProjectIdsResponse(List<UUID> projectIds) {
        this.projectIds = List.copyOf(projectIds);
    }

    public List<UUID> getProjectIds() {
        return projectIds;
    }
}
