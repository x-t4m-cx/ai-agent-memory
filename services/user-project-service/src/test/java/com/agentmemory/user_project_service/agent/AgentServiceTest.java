package com.agentmemory.user_project_service.agent;

import com.agentmemory.user_project_service.access.ApiKeySupport;
import com.agentmemory.user_project_service.agent.dto.AgentCreateRequest;
import com.agentmemory.user_project_service.agent.dto.AgentCreatedResponse;
import com.agentmemory.user_project_service.agent.dto.AgentResponse;
import com.agentmemory.user_project_service.common.exception.ApiConflictException;
import com.agentmemory.user_project_service.common.exception.ApiNotFoundException;
import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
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

class AgentServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();
    private static final UUID AGENT_ID = UUID.randomUUID();
    private static final UUID OTHER_AGENT_ID = UUID.randomUUID();
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private final AgentRepository agentRepository = mock(AgentRepository.class);
    private final AgentProjectRepository agentProjectRepository = mock(AgentProjectRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectMemberRepository projectMemberRepository = mock(ProjectMemberRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final AgentService agentService = new AgentService(agentRepository, agentProjectRepository,
            projectRepository, projectMemberRepository, userRepository);

    @Test
    void shouldCreateAgentAndReturnRawApiKey() {
        User owner = realUser(USER_ID, "dev");
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(owner));
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgentCreatedResponse response = agentService.create(new AgentCreateRequest("Bot", "Описание"), developerUser());

        String rawApiKey = response.getApiKey();
        assertThat(rawApiKey).hasSize(43).matches("[A-Za-z0-9_-]+");
        assertThat(response.getAgent().getName()).isEqualTo("Bot");
        assertThat(response.getAgent().getDescription()).isEqualTo("Описание");
        assertThat(response.getAgent().getOwnerId()).isEqualTo(USER_ID);
        assertThat(response.getAgent().getApiKeyPrefix()).isEqualTo(rawApiKey.substring(0, 12));

        ArgumentCaptor<Agent> captor = ArgumentCaptor.forClass(Agent.class);
        verify(agentRepository).save(captor.capture());
        Agent saved = captor.getValue();
        assertThat(saved.getApiKeyHash()).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(saved.getApiKeyHash()).isEqualTo(ApiKeySupport.sha256Hex(rawApiKey));
        assertThat(saved.getApiKeyHash()).isNotEqualTo(rawApiKey);
        assertThat(saved.getApiKeyPrefix()).isEqualTo(rawApiKey.substring(0, 12));
        assertThat(saved.getCreatedBy()).isSameAs(owner);
    }

    @Test
    void shouldGenerateDifferentApiKeysForEachAgent() {
        User owner = realUser(USER_ID, "dev");
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(owner));
        when(agentRepository.save(any(Agent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String firstKey = agentService.create(new AgentCreateRequest("Bot One", null), developerUser()).getApiKey();
        String secondKey = agentService.create(new AgentCreateRequest("Bot Two", null), developerUser()).getApiKey();

        assertThat(firstKey).isNotEqualTo(secondKey);
    }

    @Test
    void shouldNotStoreRawApiKeyInAgentEntity() {
        assertThat(Arrays.stream(Agent.class.getDeclaredFields()).map(Field::getName)).doesNotContain("apiKey",
                "rawApiKey");
        assertThat(Arrays.stream(Agent.class.getMethods()).map(Method::getName)).doesNotContain("getApiKey",
                "getRawApiKey");
    }

    @Test
    void shouldRejectAgentCreationForUserWithoutRoles() {
        AuthenticatedUser user = new AuthenticatedUser(USER_ID, "guest", Set.of());

        assertThatThrownBy(() -> agentService.create(new AgentCreateRequest("Bot", null), user))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(agentRepository, userRepository);
    }

    @Test
    void shouldFailCreateWhenOwnerDoesNotExist() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> agentService.create(new AgentCreateRequest("Bot", null), developerUser()))
                .isInstanceOf(ApiNotFoundException.class);
    }

    @Test
    void shouldListAllAgentsForAdmin() {
        Agent zeta = realAgent(AGENT_ID, "Zeta", realUser(USER_ID, "dev"));
        Agent alpha = realAgent(OTHER_AGENT_ID, "Alpha", realUser(OTHER_USER_ID, "other"));
        when(agentRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(zeta, alpha));

        List<AgentResponse> agents = agentService.listMine(adminUser());

        assertThat(agents).extracting(AgentResponse::getName).containsExactly("Alpha", "Zeta");
        verify(agentRepository, never()).findAllByCreatedBy_Id(any());
    }

    @Test
    void shouldListOnlyOwnAgentsForDeveloper() {
        Agent agent = realAgent(AGENT_ID, "Bot", realUser(USER_ID, "dev"));
        when(agentRepository.findAllByCreatedBy_Id(USER_ID)).thenReturn(List.of(agent));

        List<AgentResponse> agents = agentService.listMine(developerUser());

        assertThat(agents).extracting(AgentResponse::getId).containsExactly(AGENT_ID);
        verify(agentRepository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void shouldRejectAgentListForUserWithoutRoles() {
        AuthenticatedUser user = new AuthenticatedUser(USER_ID, "guest", Set.of());

        assertThatThrownBy(() -> agentService.listMine(user)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(agentRepository);
    }

    @Test
    void shouldAttachOwnAgentToOwnProject() {
        User owner = realUser(USER_ID, "dev");
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", owner);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(false);
        when(agentProjectRepository.save(any(AgentProject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgentResponse response = agentService.attach(PROJECT_ID, AGENT_ID, developerUser());

        assertThat(response.getId()).isEqualTo(AGENT_ID);
        ArgumentCaptor<AgentProject> captor = ArgumentCaptor.forClass(AgentProject.class);
        verify(agentProjectRepository).save(captor.capture());
        assertThat(captor.getValue().getAgent()).isSameAs(agent);
        assertThat(captor.getValue().getProject()).isSameAs(project);
    }

    @Test
    void shouldRejectAttachToForeignProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> agentService.attach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(agentProjectRepository);
    }

    @Test
    void shouldRejectAttachingAgentOfAnotherUser() {
        User otherOwner = realUser(OTHER_USER_ID, "other");
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", otherOwner);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentService.attach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verify(agentProjectRepository, never()).save(any(AgentProject.class));
    }

    @Test
    void shouldRejectDuplicateAttach() {
        User owner = realUser(USER_ID, "dev");
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", owner);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(true);

        assertThatThrownBy(() -> agentService.attach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(ApiConflictException.class);
        verify(agentProjectRepository, never()).save(any(AgentProject.class));
    }

    @Test
    void shouldAllowAdminToAttachAnyAgent() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", realUser(OTHER_USER_ID, "other"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(false);
        when(agentProjectRepository.save(any(AgentProject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AgentResponse response = agentService.attach(PROJECT_ID, AGENT_ID, adminUser());

        assertThat(response.getId()).isEqualTo(AGENT_ID);
        verify(agentProjectRepository).save(any(AgentProject.class));
        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void shouldFailAttachWhenProjectDoesNotExist() {
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> agentService.attach(PROJECT_ID, AGENT_ID, adminUser()))
                .isInstanceOf(ApiNotFoundException.class);
    }

    @Test
    void shouldFailAttachWhenAgentDoesNotExist() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> agentService.attach(PROJECT_ID, AGENT_ID, adminUser()))
                .isInstanceOf(ApiNotFoundException.class);
    }

    @Test
    void shouldDetachAgentFromProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", realUser(USER_ID, "dev"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(true);

        agentService.detach(PROJECT_ID, AGENT_ID, developerUser());

        verify(agentProjectRepository).deleteByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID);
    }

    @Test
    void shouldAllowAdminToDetachAnyAgent() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", realUser(OTHER_USER_ID, "other"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(true);

        agentService.detach(PROJECT_ID, AGENT_ID, adminUser());

        verify(agentProjectRepository).deleteByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID);
        verifyNoInteractions(projectMemberRepository);
    }

    @Test
    void shouldRejectDetachOfAnotherUserAgent() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", realUser(OTHER_USER_ID, "other"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentService.detach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verify(agentProjectRepository, never()).existsByAgent_IdAndProject_Id(any(), any());
        verify(agentProjectRepository, never()).deleteByAgent_IdAndProject_Id(any(), any());
    }

    @Test
    void shouldFailDetachWhenAgentDoesNotExist() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> agentService.detach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(ApiNotFoundException.class);
        verifyNoInteractions(agentProjectRepository);
    }

    @Test
    void shouldFailDetachWhenBindingDoesNotExist() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        Agent agent = realAgent(AGENT_ID, "Bot", realUser(USER_ID, "dev"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(false);

        assertThatThrownBy(() -> agentService.detach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(ApiNotFoundException.class);
        verify(agentProjectRepository, never()).deleteByAgent_IdAndProject_Id(any(), any());
    }

    @Test
    void shouldRejectDetachFromForeignProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> agentService.detach(PROJECT_ID, AGENT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(agentProjectRepository);
    }

    @Test
    void shouldListProjectAgentsSortedByName() {
        User creator = realUser(ADMIN_ID, "admin");
        Project project = realProject(PROJECT_ID, creator);
        Agent zeta = realAgent(AGENT_ID, "Zeta", creator);
        Agent alpha = realAgent(OTHER_AGENT_ID, "Alpha", creator);
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(agentProjectRepository.findAllByProject_Id(PROJECT_ID))
                .thenReturn(List.of(new AgentProject(zeta, project), new AgentProject(alpha, project)));

        List<AgentResponse> agents = agentService.listProjectAgents(PROJECT_ID, adminUser());

        assertThat(agents).extracting(AgentResponse::getName).containsExactly("Alpha", "Zeta");
    }

    @Test
    void shouldRejectListingAgentsOfForeignProject() {
        Project project = realProject(PROJECT_ID, realUser(ADMIN_ID, "admin"));
        when(projectRepository.findById(PROJECT_ID)).thenReturn(Optional.of(project));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> agentService.listProjectAgents(PROJECT_ID, developerUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(agentProjectRepository);
    }

    private static AuthenticatedUser adminUser() {
        return new AuthenticatedUser(ADMIN_ID, "admin", Set.of(RoleName.ADMIN));
    }

    private static AuthenticatedUser developerUser() {
        return new AuthenticatedUser(USER_ID, "dev", Set.of(RoleName.DEVELOPER));
    }

    private static User realUser(UUID id, String login) {
        User user = new User(login, "argon2-hash", "Пользователь " + login, login + "@example.com");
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
        Agent agent = new Agent(name, "Описание", "b".repeat(64), "prefix123456", owner);
        ReflectionTestUtils.setField(agent, "id", id);
        ReflectionTestUtils.setField(agent, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(agent, "apiKeyCreatedAt", CREATED_AT);
        return agent;
    }
}
