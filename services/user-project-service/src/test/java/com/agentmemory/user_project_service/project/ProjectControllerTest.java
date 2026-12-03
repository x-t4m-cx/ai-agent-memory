package com.agentmemory.user_project_service.project;

import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.project.dto.MemberResponse;
import com.agentmemory.user_project_service.project.dto.ProjectMemberRequest;
import com.agentmemory.user_project_service.project.dto.ProjectRequest;
import com.agentmemory.user_project_service.project.dto.ProjectResponse;
import com.agentmemory.user_project_service.project.dto.UserSummary;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();
    private static final UUID TARGET_USER_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private final ProjectService projectService = mock(ProjectService.class);
    private final ProjectController controller = new ProjectController(projectService);
    private final AuthenticatedUser admin = new AuthenticatedUser(USER_ID, "admin", Set.of(RoleName.ADMIN));

    @Test
    void shouldReturnProjectList() {
        ProjectResponse response = projectResponse();
        when(projectService.listAccessible(admin)).thenReturn(List.of(response));

        List<ProjectResponse> result = controller.listAccessible(admin);

        assertThat(result).containsExactly(response);
    }

    @Test
    void shouldCreateProjectWithCreatedStatus() {
        ProjectRequest request = new ProjectRequest("Alpha", "Описание");
        ProjectResponse response = projectResponse();
        when(projectService.create(request, admin)).thenReturn(response);

        ResponseEntity<ProjectResponse> result = controller.create(request, admin);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(result.getBody()).isSameAs(response);
    }

    @Test
    void shouldReturnProjectById() {
        ProjectResponse response = projectResponse();
        when(projectService.get(PROJECT_ID, admin)).thenReturn(response);

        assertThat(controller.get(PROJECT_ID, admin)).isSameAs(response);
    }

    @Test
    void shouldUpdateProject() {
        ProjectRequest request = new ProjectRequest("Renamed", null);
        ProjectResponse response = projectResponse();
        when(projectService.update(PROJECT_ID, request, admin)).thenReturn(response);

        assertThat(controller.update(PROJECT_ID, request, admin)).isSameAs(response);
    }

    @Test
    void shouldDeleteProjectWithNoContentStatus() {
        ResponseEntity<Void> result = controller.delete(PROJECT_ID, admin);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(projectService).delete(PROJECT_ID, admin);
    }

    @Test
    void shouldReturnProjectMembers() {
        MemberResponse member = new MemberResponse(TARGET_USER_ID, "dev", "Разработчик", NOW);
        when(projectService.listMembers(PROJECT_ID, admin)).thenReturn(List.of(member));

        assertThat(controller.listMembers(PROJECT_ID, admin)).containsExactly(member);
    }

    @Test
    void shouldAddMemberWithCreatedStatus() {
        ProjectMemberRequest request = new ProjectMemberRequest(TARGET_USER_ID);
        MemberResponse member = new MemberResponse(TARGET_USER_ID, "dev", "Разработчик", NOW);
        when(projectService.addMember(PROJECT_ID, TARGET_USER_ID, admin)).thenReturn(member);

        ResponseEntity<MemberResponse> result = controller.addMember(PROJECT_ID, request, admin);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(result.getBody()).isSameAs(member);
    }

    @Test
    void shouldRemoveMemberWithNoContentStatus() {
        ResponseEntity<Void> result = controller.removeMember(PROJECT_ID, TARGET_USER_ID, admin);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(projectService).removeMember(PROJECT_ID, TARGET_USER_ID, admin);
    }

    private static ProjectResponse projectResponse() {
        return new ProjectResponse(PROJECT_ID, "Alpha", "Описание", new UserSummary(USER_ID, "admin"), NOW, 1, 2);
    }
}
