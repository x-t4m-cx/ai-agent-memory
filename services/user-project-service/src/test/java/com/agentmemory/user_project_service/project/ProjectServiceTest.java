package com.agentmemory.user_project_service.project;

import com.agentmemory.user_project_service.common.exception.ApiBadRequestException;
import com.agentmemory.user_project_service.common.exception.ApiConflictException;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.ProjectMember;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.project.dto.MemberResponse;
import com.agentmemory.user_project_service.project.dto.ProjectRequest;
import com.agentmemory.user_project_service.project.dto.ProjectResponse;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectServiceTest {

    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID DEVELOPER_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();
    private static final UUID OTHER_PROJECT_ID = UUID.randomUUID();
    private static final UUID AGENT_ID = UUID.randomUUID();
    private static final UUID OTHER_AGENT_ID = UUID.randomUUID();
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectMemberRepository projectMemberRepository = mock(ProjectMemberRepository.class);
    private final AgentProjectRepository agentProjectRepository = mock(AgentProjectRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ProjectService projectService = new ProjectService(projectRepository, projectMemberRepository,
            agentProjectRepository, userRepository);

    @Test
    void shouldListAllProjectsForAdmin() {
        Project first = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        Project second = realProject(OTHER_PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(first, second));

        List<ProjectResponse> projects = projectService.listAccessible(adminUser());

        assertThat(projects).extracting(ProjectResponse::getId).containsExactly(PROJECT_ID, OTHER_PROJECT_ID);
        verify(projectRepository, never()).findAllByMemberId(any());
    }

    @Test
    void shouldListOnlyMemberProjectsForDeveloper() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findAllByMemberId(DEVELOPER_ID)).thenReturn(List.of(project));

        List<ProjectResponse> projects = projectService.listAccessible(developerUser());

        assertThat(projects).extracting(ProjectResponse::getId).containsExactly(PROJECT_ID);
        verify(projectRepository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void shouldRejectListingForUserWithoutRoles() {
        AuthenticatedUser user = new AuthenticatedUser(UUID.randomUUID(), "guest", Set.of());

        assertThatThrownBy(() -> projectService.listAccessible(user)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(projectRepository);
    }

    @Test
    void shouldReturnProjectWithCountsForAdmin() {
        User creator = realUser(ADMIN_ID, "admin", "Администратор");
        Project project = realProject(PROJECT_ID, creator);
        project.addMember(new ProjectMember(project, realUser(DEVELOPER_ID, "dev", "Разработчик")));
        Agent agent = new Agent("Bot", "Описание", "a".repeat(64), "abcdefghijkl", creator);
        ReflectionTestUtils.setField(agent, "id", UUID.randomUUID());
        project.addAgent(new AgentProject(agent, project));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));

        ProjectResponse response = projectService.get(PROJECT_ID, adminUser());

        assertThat(response.getId()).isEqualTo(PROJECT_ID);
        assertThat(response.getCreatedBy().getId()).isEqualTo(ADMIN_ID);
        assertThat(response.getCreatedBy().getLogin()).isEqualTo("admin");
        assertThat(response.getMemberCount()).isEqualTo(1);
        assertThat(response.getAgentCount()).isEqualTo(1);
        assertThat(response.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    void shouldReturnProjectForMemberDeveloper() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(true);

        ProjectResponse response = projectService.get(PROJECT_ID, developerUser());

        assertThat(response.getId()).isEqualTo(PROJECT_ID);
    }

    @Test
    void shouldRejectAccessToForeignProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(false);

        assertThatThrownBy(() -> projectService.get(PROJECT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldFailWhenProjectDoesNotExist() {
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.get(PROJECT_ID, adminUser())).isInstanceOf(ApiNotFoundException.class);
    }

    @Test
    void shouldCreateProjectWhenUserIsAdmin() {
        User creator = realUser(ADMIN_ID, "admin", "Администратор");
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(creator));
        when(projectRepository.save(any(Project.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProjectResponse response = projectService.create(new ProjectRequest("Alpha", "Описание"), adminUser());

        assertThat(response.getName()).isEqualTo("Alpha");
        assertThat(response.getDescription()).isEqualTo("Описание");
        assertThat(response.getCreatedBy().getId()).isEqualTo(ADMIN_ID);
        ArgumentCaptor<Project> captor = ArgumentCaptor.forClass(Project.class);
        verify(projectRepository).save(captor.capture());
        assertThat(captor.getValue().getCreatedBy()).isSameAs(creator);
        assertThat(captor.getValue().getName()).isEqualTo("Alpha");
    }

    @Test
    void shouldRejectProjectCreationForDeveloper() {
        assertThatThrownBy(() -> projectService.create(new ProjectRequest("Alpha", null), developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(projectRepository, userRepository);
    }

    @Test
    void shouldFailCreateWhenCreatorDoesNotExist() {
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.create(new ProjectRequest("Alpha", null), adminUser()))
                .isInstanceOf(ApiNotFoundException.class);
    }

    @Test
    void shouldUpdateProjectWhenUserIsAdmin() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectRepository.save(project)).thenAnswer(invocation -> invocation.getArgument(0));

        ProjectResponse response = projectService.update(PROJECT_ID, new ProjectRequest("Renamed", "Новое описание"),
                adminUser());

        assertThat(response.getName()).isEqualTo("Renamed");
        assertThat(response.getDescription()).isEqualTo("Новое описание");
        assertThat(project.getName()).isEqualTo("Renamed");
    }

    @Test
    void shouldRejectProjectUpdateForDeveloper() {
        assertThatThrownBy(
                () -> projectService.update(PROJECT_ID, new ProjectRequest("Renamed", null), developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(projectRepository);
    }

    @Test
    void shouldDeleteProjectWhenUserIsAdmin() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));

        projectService.delete(PROJECT_ID, adminUser());

        verify(projectRepository).delete(project);
    }

    @Test
    void shouldRejectProjectDeletionForDeveloper() {
        assertThatThrownBy(() -> projectService.delete(PROJECT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(projectRepository);
    }

    @Test
    void shouldListMembersSortedByLogin() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        ProjectMember bob = new ProjectMember(project, realUser(UUID.randomUUID(), "bob", "Боб"));
        ProjectMember alice = new ProjectMember(project, realUser(UUID.randomUUID(), "alice", "Алиса"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.findAllByProject_Id(PROJECT_ID)).thenReturn(List.of(bob, alice));

        List<MemberResponse> members = projectService.listMembers(PROJECT_ID, adminUser());

        assertThat(members).extracting(MemberResponse::getLogin).containsExactly("alice", "bob");
        assertThat(members.get(0).getFullName()).isEqualTo("Алиса");
    }

    @Test
    void shouldRejectListingMembersOfForeignProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(false);

        assertThatThrownBy(() -> projectService.listMembers(PROJECT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldAddDeveloperToProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        User member = mock(User.class);
        when(member.hasRole(RoleName.DEVELOPER)).thenReturn(true);
        when(member.getId()).thenReturn(DEVELOPER_ID);
        when(member.getLogin()).thenReturn("dev");
        when(member.getFullName()).thenReturn("Разработчик");
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(userRepository.findById(DEVELOPER_ID)).thenReturn(Optional.of(member));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(false);
        when(projectMemberRepository.save(any(ProjectMember.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MemberResponse response = projectService.addMember(PROJECT_ID, DEVELOPER_ID, adminUser());

        assertThat(response.getUserId()).isEqualTo(DEVELOPER_ID);
        assertThat(response.getLogin()).isEqualTo("dev");
        ArgumentCaptor<ProjectMember> captor = ArgumentCaptor.forClass(ProjectMember.class);
        verify(projectMemberRepository).save(captor.capture());
        assertThat(captor.getValue().getProject()).isSameAs(project);
        assertThat(captor.getValue().getUser()).isSameAs(member);
    }

    @Test
    void shouldRejectAddingUserWithoutDeveloperRole() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        User member = mock(User.class);
        when(member.hasRole(RoleName.DEVELOPER)).thenReturn(false);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(userRepository.findById(DEVELOPER_ID)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> projectService.addMember(PROJECT_ID, DEVELOPER_ID, adminUser()))
                .isInstanceOf(ApiBadRequestException.class);
        verify(projectMemberRepository, never()).save(any(ProjectMember.class));
    }

    @Test
    void shouldRejectDuplicateMember() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        User member = mock(User.class);
        when(member.hasRole(RoleName.DEVELOPER)).thenReturn(true);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(userRepository.findById(DEVELOPER_ID)).thenReturn(Optional.of(member));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(true);

        assertThatThrownBy(() -> projectService.addMember(PROJECT_ID, DEVELOPER_ID, adminUser()))
                .isInstanceOf(ApiConflictException.class);
        verify(projectMemberRepository, never()).save(any(ProjectMember.class));
    }

    @Test
    void shouldFailAddingUnknownUser() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(userRepository.findById(DEVELOPER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> projectService.addMember(PROJECT_ID, DEVELOPER_ID, adminUser()))
                .isInstanceOf(ApiNotFoundException.class);
    }

    @Test
    void shouldRejectAddingMemberForDeveloper() {
        assertThatThrownBy(() -> projectService.addMember(PROJECT_ID, DEVELOPER_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(projectRepository, projectMemberRepository);
    }

    @Test
    void shouldRemoveMemberFromProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(true);
        when(agentProjectRepository.findAllByProject_Id(PROJECT_ID)).thenReturn(List.of());

        projectService.removeMember(PROJECT_ID, DEVELOPER_ID, adminUser());

        verify(projectMemberRepository).deleteByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID);
    }

    @Test
    void shouldDetachAgentsOwnedByRemovedMember() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        Agent removedAgent = realAgent(AGENT_ID, "Removed", realUser(DEVELOPER_ID, "dev", "Разработчик"));
        Agent otherAgent = realAgent(OTHER_AGENT_ID, "Other", realUser(OTHER_USER_ID, "other", "Другой"));
        Agent orphanAgent = realAgent(UUID.randomUUID(), "Orphan", null);
        AgentProject removedLink = new AgentProject(removedAgent, project);
        AgentProject otherLink = new AgentProject(otherAgent, project);
        AgentProject orphanLink = new AgentProject(orphanAgent, project);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(true);
        when(agentProjectRepository.findAllByProject_Id(PROJECT_ID))
                .thenReturn(List.of(removedLink, otherLink, orphanLink));

        projectService.removeMember(PROJECT_ID, DEVELOPER_ID, adminUser());

        verify(projectMemberRepository).deleteByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID);
        verify(agentProjectRepository).delete(removedLink);
        verify(agentProjectRepository, never()).delete(otherLink);
        verify(agentProjectRepository, never()).delete(orphanLink);
    }

    @Test
    void shouldFailRemovingMissingMember() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin", "Администратор"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, DEVELOPER_ID)).thenReturn(false);

        assertThatThrownBy(() -> projectService.removeMember(PROJECT_ID, DEVELOPER_ID, adminUser()))
                .isInstanceOf(ApiNotFoundException.class);
        verify(projectMemberRepository, never()).deleteByProject_IdAndUser_Id(any(), any());
    }

    private static AuthenticatedUser adminUser() {
        return new AuthenticatedUser(ADMIN_ID, "admin", Set.of(RoleName.ADMIN));
    }

    private static AuthenticatedUser developerUser() {
        return new AuthenticatedUser(DEVELOPER_ID, "dev", Set.of(RoleName.DEVELOPER));
    }

    private static User realUser(UUID id, String login, String fullName) {
        User user = new User(login, "argon2-hash", fullName, login + "@example.com");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Project realProject(UUID id, User creator) {
        Project project = new Project("Alpha", "Описание", creator);
        ReflectionTestUtils.setField(project, "id", id);
        ReflectionTestUtils.setField(project, "createdAt", CREATED_AT);
        return project;
    }

    private static Agent realAgent(UUID id, String name, User owner) {
        Agent agent = new Agent(name, "Описание", "c".repeat(64), "abcdefghijkl", owner);
        ReflectionTestUtils.setField(agent, "id", id);
        ReflectionTestUtils.setField(agent, "createdAt", CREATED_AT);
        return agent;
    }
}
