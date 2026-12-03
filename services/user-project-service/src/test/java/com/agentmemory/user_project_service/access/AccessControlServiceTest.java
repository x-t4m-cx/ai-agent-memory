package com.agentmemory.user_project_service.access;

import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.ProjectMember;
import com.agentmemory.user_project_service.entity.User;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.repository.ProjectMemberRepository;
import com.agentmemory.user_project_service.repository.ProjectRepository;
import com.agentmemory.user_project_service.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccessControlServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();
    private static final UUID OTHER_PROJECT_ID = UUID.randomUUID();
    private static final UUID AGENT_ID = UUID.randomUUID();
    private static final String RAW_API_KEY = "raw-api-key-for-tests";
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private final UserRepository userRepository = mock(UserRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final ProjectMemberRepository projectMemberRepository = mock(ProjectMemberRepository.class);
    private final AgentRepository agentRepository = mock(AgentRepository.class);
    private final AgentProjectRepository agentProjectRepository = mock(AgentProjectRepository.class);
    private final AccessControlService accessControlService = new AccessControlService(userRepository,
            projectRepository, projectMemberRepository, agentRepository, agentProjectRepository);

    @Test
    void shouldAllowAdminToAccessExistingProject() {
        User admin = mock(User.class);
        when(admin.isEnabled()).thenReturn(true);
        when(admin.hasRole(RoleName.ADMIN)).thenReturn(true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(admin));
        when(projectRepository.existsById(PROJECT_ID)).thenReturn(true);

        assertThat(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).isTrue();
        verify(projectMemberRepository, never()).existsByProject_IdAndUser_Id(any(), any());
    }

    @Test
    void shouldDenyAdminAccessToMissingProject() {
        User admin = mock(User.class);
        when(admin.isEnabled()).thenReturn(true);
        when(admin.hasRole(RoleName.ADMIN)).thenReturn(true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(admin));
        when(projectRepository.existsById(PROJECT_ID)).thenReturn(false);

        assertThat(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).isFalse();
    }

    @Test
    void shouldAllowDeveloperOnlyToMemberProject() {
        User developer = mock(User.class);
        when(developer.isEnabled()).thenReturn(true);
        when(developer.hasRole(RoleName.ADMIN)).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(developer));
        when(projectMemberRepository.existsByProject_IdAndUser_Id(PROJECT_ID, USER_ID)).thenReturn(true);
        when(projectMemberRepository.existsByProject_IdAndUser_Id(OTHER_PROJECT_ID, USER_ID)).thenReturn(false);

        assertThat(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).isTrue();
        assertThat(accessControlService.canUserAccessProject(USER_ID, OTHER_PROJECT_ID)).isFalse();
        verify(projectRepository, never()).existsById(any());
    }

    @Test
    void shouldDenyAccessForDisabledUser() {
        User disabled = mock(User.class);
        when(disabled.isEnabled()).thenReturn(false);
        when(disabled.hasRole(RoleName.ADMIN)).thenReturn(true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(disabled));

        assertThat(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).isFalse();
        verifyNoInteractions(projectRepository, projectMemberRepository);
    }

    @Test
    void shouldDenyAccessForUnknownUser() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThat(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).isFalse();
    }

    @Test
    void shouldDenyAccessForNullIdentifiers() {
        assertThat(accessControlService.canUserAccessProject(null, PROJECT_ID)).isFalse();
        assertThat(accessControlService.canUserAccessProject(USER_ID, null)).isFalse();
        verifyNoInteractions(userRepository, projectRepository, projectMemberRepository);
    }

    @Test
    void shouldAuthenticateAgentByApiKeyHash() {
        String hash = ApiKeySupport.sha256Hex(RAW_API_KEY);
        Agent agent = realAgent(AGENT_ID, hash);
        when(agentRepository.findByApiKeyHash(hash)).thenReturn(Optional.of(agent));

        Optional<UUID> agentId = accessControlService.authenticateAgent(RAW_API_KEY);

        assertThat(agentId).contains(AGENT_ID);
        verify(agentRepository).findByApiKeyHash(hash);
    }

    @Test
    void shouldNotAuthenticateRevokedAgentKey() {
        String hash = ApiKeySupport.sha256Hex(RAW_API_KEY);
        Agent agent = realAgent(AGENT_ID, hash);
        agent.revokeApiKey();
        when(agentRepository.findByApiKeyHash(hash)).thenReturn(Optional.of(agent));

        assertThat(accessControlService.authenticateAgent(RAW_API_KEY)).isEmpty();
    }

    @Test
    void shouldNotAuthenticateUnknownKey() {
        String hash = ApiKeySupport.sha256Hex("unknown-key");
        when(agentRepository.findByApiKeyHash(hash)).thenReturn(Optional.empty());

        assertThat(accessControlService.authenticateAgent("unknown-key")).isEmpty();
    }

    @Test
    void shouldNotAuthenticateBlankKey() {
        assertThat(accessControlService.authenticateAgent(null)).isEmpty();
        assertThat(accessControlService.authenticateAgent("   ")).isEmpty();
        verifyNoInteractions(agentRepository);
    }

    @Test
    void shouldNotAuthenticateAgentWithoutStoredHash() {
        Agent agent = mock(Agent.class);
        when(agent.getApiKeyHash()).thenReturn(null);
        when(agent.isApiKeyActive()).thenReturn(true);
        String hash = ApiKeySupport.sha256Hex(RAW_API_KEY);
        when(agentRepository.findByApiKeyHash(hash)).thenReturn(Optional.of(agent));

        assertThat(accessControlService.authenticateAgent(RAW_API_KEY)).isEmpty();
    }

    @Test
    void shouldAuthenticateAgentWithEnabledOwner() {
        String hash = ApiKeySupport.sha256Hex(RAW_API_KEY);
        Agent agent = realAgent(AGENT_ID, hash, owner(true));
        when(agentRepository.findByApiKeyHash(hash)).thenReturn(Optional.of(agent));

        assertThat(accessControlService.authenticateAgent(RAW_API_KEY)).contains(AGENT_ID);
    }

    @Test
    void shouldNotAuthenticateAgentWithDisabledOwner() {
        String hash = ApiKeySupport.sha256Hex(RAW_API_KEY);
        Agent agent = realAgent(AGENT_ID, hash, owner(false));
        when(agentRepository.findByApiKeyHash(hash)).thenReturn(Optional.of(agent));

        assertThat(accessControlService.authenticateAgent(RAW_API_KEY)).isEmpty();
    }

    @Test
    void shouldAllowActiveAgentBoundToProject() {
        Agent agent = realAgent(AGENT_ID, "c".repeat(64));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(true);

        assertThat(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).isTrue();
    }

    @Test
    void shouldDenyRevokedAgentAccess() {
        Agent agent = realAgent(AGENT_ID, "c".repeat(64));
        agent.revokeApiKey();
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));

        assertThat(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).isFalse();
        verify(agentProjectRepository, never()).existsByAgent_IdAndProject_Id(any(), any());
    }

    @Test
    void shouldDenyAgentAccessWhenOwnerIsDisabled() {
        Agent agent = realAgent(AGENT_ID, "c".repeat(64), owner(false));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));

        assertThat(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).isFalse();
        verify(agentProjectRepository, never()).existsByAgent_IdAndProject_Id(any(), any());
    }

    @Test
    void shouldAllowAgentAccessWhenOwnerIsEnabled() {
        Agent agent = realAgent(AGENT_ID, "c".repeat(64), owner(true));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(true);

        assertThat(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).isTrue();
    }

    @Test
    void shouldDenyAgentAccessWhenAgentDoesNotExist() {
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.empty());

        assertThat(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).isFalse();
    }

    @Test
    void shouldDenyAgentAccessWithoutBinding() {
        Agent agent = realAgent(AGENT_ID, "c".repeat(64));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.existsByAgent_IdAndProject_Id(AGENT_ID, PROJECT_ID)).thenReturn(false);

        assertThat(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).isFalse();
    }

    @Test
    void shouldListAllProjectIdsForAdmin() {
        User admin = mock(User.class);
        when(admin.isEnabled()).thenReturn(true);
        when(admin.hasRole(RoleName.ADMIN)).thenReturn(true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(admin));
        Project first = realProject(PROJECT_ID);
        Project second = realProject(OTHER_PROJECT_ID);
        when(projectRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(first, second));

        assertThat(accessControlService.listAccessibleProjectIds(USER_ID)).containsExactly(PROJECT_ID,
                OTHER_PROJECT_ID);
        verify(projectMemberRepository, never()).findAllByUser_Id(any());
    }

    @Test
    void shouldListMemberProjectIdsForDeveloper() {
        User developer = mock(User.class);
        when(developer.isEnabled()).thenReturn(true);
        when(developer.hasRole(RoleName.ADMIN)).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(developer));
        Project project = realProject(PROJECT_ID);
        when(projectMemberRepository.findAllByUser_Id(USER_ID))
                .thenReturn(List.of(new ProjectMember(project, developer)));

        assertThat(accessControlService.listAccessibleProjectIds(USER_ID)).containsExactly(PROJECT_ID);
        verify(projectRepository, never()).findAllByOrderByCreatedAtDesc();
    }

    @Test
    void shouldReturnEmptyProjectIdsForDisabledUser() {
        User disabled = mock(User.class);
        when(disabled.isEnabled()).thenReturn(false);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(disabled));

        assertThat(accessControlService.listAccessibleProjectIds(USER_ID)).isEmpty();
        verifyNoInteractions(projectRepository, projectMemberRepository);
    }

    @Test
    void shouldReturnEmptyProjectIdsForUnknownUser() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThat(accessControlService.listAccessibleProjectIds(USER_ID)).isEmpty();
        assertThat(accessControlService.listAccessibleProjectIds(null)).isEmpty();
    }

    private static Agent realAgent(UUID id, String hash) {
        return realAgent(id, hash, null);
    }

    private static Agent realAgent(UUID id, String hash, User owner) {
        Agent agent = new Agent("Bot", "Описание", hash, "abcdefghijkl", owner);
        ReflectionTestUtils.setField(agent, "id", id);
        ReflectionTestUtils.setField(agent, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(agent, "apiKeyCreatedAt", CREATED_AT);
        ReflectionTestUtils.setField(agent, "apiKeyRevokedAt", null);
        return agent;
    }

    private static User owner(boolean enabled) {
        User user = mock(User.class);
        when(user.isEnabled()).thenReturn(enabled);
        return user;
    }

    private static Project realProject(UUID id) {
        Project project = new Project("Alpha", "Описание", null);
        ReflectionTestUtils.setField(project, "id", id);
        ReflectionTestUtils.setField(project, "createdAt", CREATED_AT);
        return project;
    }
}
