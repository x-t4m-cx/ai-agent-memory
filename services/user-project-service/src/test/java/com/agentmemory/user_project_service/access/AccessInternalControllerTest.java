package com.agentmemory.user_project_service.access;

import com.agentmemory.user_project_service.access.dto.AccessCheckResponse;
import com.agentmemory.user_project_service.access.dto.AgentAccessRequest;
import com.agentmemory.user_project_service.access.dto.AgentAccessResponse;
import com.agentmemory.user_project_service.access.dto.AgentAuthenticateRequest;
import com.agentmemory.user_project_service.access.dto.AgentAuthenticateResponse;
import com.agentmemory.user_project_service.access.dto.ProjectIdsResponse;
import com.agentmemory.user_project_service.access.dto.SessionIntrospectRequest;
import com.agentmemory.user_project_service.access.dto.SessionIntrospectResponse;
import com.agentmemory.user_project_service.access.dto.UserAccessRequest;
import com.agentmemory.user_project_service.entity.Agent;
import com.agentmemory.user_project_service.entity.AgentProject;
import com.agentmemory.user_project_service.entity.Project;
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import com.agentmemory.user_project_service.security.SessionAuthenticator;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccessInternalControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();
    private static final UUID AGENT_ID = UUID.randomUUID();
    private static final String RAW_API_KEY = "raw-api-key";
    private static final String SESSION_TOKEN = "session-token";
    private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private final AccessControlService accessControlService = mock(AccessControlService.class);
    private final AgentRepository agentRepository = mock(AgentRepository.class);
    private final AgentProjectRepository agentProjectRepository = mock(AgentProjectRepository.class);
    private final SessionAuthenticator sessionAuthenticator = mock(SessionAuthenticator.class);
    private final InternalAccessController controller = new InternalAccessController(accessControlService,
            agentRepository, agentProjectRepository, sessionAuthenticator);

    @Test
    void shouldReportAllowedUserAccess() {
        when(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).thenReturn(true);

        AccessCheckResponse response = controller.checkUserAccess(new UserAccessRequest(USER_ID, PROJECT_ID));

        assertThat(response.isAllowed()).isTrue();
        verify(accessControlService).canUserAccessProject(USER_ID, PROJECT_ID);
    }

    @Test
    void shouldReportDeniedUserAccess() {
        when(accessControlService.canUserAccessProject(USER_ID, PROJECT_ID)).thenReturn(false);

        AccessCheckResponse response = controller.checkUserAccess(new UserAccessRequest(USER_ID, PROJECT_ID));

        assertThat(response.isAllowed()).isFalse();
    }

    @Test
    void shouldReportAllowedAgentAccess() {
        when(accessControlService.authenticateAgent(RAW_API_KEY)).thenReturn(Optional.of(AGENT_ID));
        when(accessControlService.canAgentAccessProject(AGENT_ID, PROJECT_ID)).thenReturn(true);

        AgentAccessResponse response = controller.checkAgentAccess(new AgentAccessRequest(RAW_API_KEY, PROJECT_ID));

        assertThat(response.isAllowed()).isTrue();
        assertThat(response.getAgentId()).isEqualTo(AGENT_ID);
    }

    @Test
    void shouldReportDeniedAgentAccessForUnknownKey() {
        when(accessControlService.authenticateAgent(RAW_API_KEY)).thenReturn(Optional.empty());

        AgentAccessResponse response = controller.checkAgentAccess(new AgentAccessRequest(RAW_API_KEY, PROJECT_ID));

        assertThat(response.isAllowed()).isFalse();
        assertThat(response.getAgentId()).isNull();
        verifyNoInteractions(agentRepository);
    }

    @Test
    void shouldListAccessibleProjectIds() {
        when(accessControlService.listAccessibleProjectIds(USER_ID)).thenReturn(List.of(PROJECT_ID));

        ProjectIdsResponse response = controller.listUserProjects(USER_ID);

        assertThat(response.getProjectIds()).containsExactly(PROJECT_ID);
    }

    @Test
    void shouldAuthenticateActiveAgent() {
        Agent agent = realAgent("Bot");
        Project project = realProject();
        when(accessControlService.authenticateAgent(RAW_API_KEY)).thenReturn(Optional.of(AGENT_ID));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.of(agent));
        when(agentProjectRepository.findAllByAgent_Id(AGENT_ID)).thenReturn(List.of(new AgentProject(agent, project)));

        AgentAuthenticateResponse response = controller.authenticateAgent(new AgentAuthenticateRequest(RAW_API_KEY));

        assertThat(response.isActive()).isTrue();
        assertThat(response.getAgentId()).isEqualTo(AGENT_ID);
        assertThat(response.getName()).isEqualTo("Bot");
        assertThat(response.getProjectIds()).containsExactly(PROJECT_ID);
    }

    @Test
    void shouldReturnInactiveForUnknownAgentKey() {
        when(accessControlService.authenticateAgent(RAW_API_KEY)).thenReturn(Optional.empty());

        AgentAuthenticateResponse response = controller.authenticateAgent(new AgentAuthenticateRequest(RAW_API_KEY));

        assertThat(response.isActive()).isFalse();
        assertThat(response.getAgentId()).isNull();
        assertThat(response.getProjectIds()).isEmpty();
        verifyNoInteractions(agentRepository, agentProjectRepository);
    }

    @Test
    void shouldReturnInactiveWhenAgentIsMissingInRepository() {
        when(accessControlService.authenticateAgent(RAW_API_KEY)).thenReturn(Optional.of(AGENT_ID));
        when(agentRepository.findById(AGENT_ID)).thenReturn(Optional.empty());

        AgentAuthenticateResponse response = controller.authenticateAgent(new AgentAuthenticateRequest(RAW_API_KEY));

        assertThat(response.isActive()).isFalse();
        verifyNoInteractions(agentProjectRepository);
    }

    @Test
    void shouldIntrospectActiveSession() {
        AuthenticatedUser user = new AuthenticatedUser(USER_ID, "admin", Set.of(RoleName.ADMIN, RoleName.DEVELOPER));
        when(sessionAuthenticator.authenticate(SESSION_TOKEN)).thenReturn(Optional.of(user));

        SessionIntrospectResponse response = controller.introspectSession(new SessionIntrospectRequest(SESSION_TOKEN));

        assertThat(response.isActive()).isTrue();
        assertThat(response.getUserId()).isEqualTo(USER_ID);
        assertThat(response.getLogin()).isEqualTo("admin");
        assertThat(response.getRoles()).containsExactly("ADMIN", "DEVELOPER");
    }

    @Test
    void shouldIntrospectInactiveSession() {
        when(sessionAuthenticator.authenticate(SESSION_TOKEN)).thenReturn(Optional.empty());

        SessionIntrospectResponse response = controller.introspectSession(new SessionIntrospectRequest(SESSION_TOKEN));

        assertThat(response.isActive()).isFalse();
        assertThat(response.getUserId()).isNull();
        assertThat(response.getLogin()).isNull();
        assertThat(response.getRoles()).isEmpty();
    }

    private static Agent realAgent(String name) {
        Agent agent = new Agent(name, "Описание", "d".repeat(64), "abcdefghijkl", null);
        ReflectionTestUtils.setField(agent, "id", AGENT_ID);
        ReflectionTestUtils.setField(agent, "createdAt", CREATED_AT);
        ReflectionTestUtils.setField(agent, "apiKeyCreatedAt", CREATED_AT);
        return agent;
    }

    private static Project realProject() {
        Project project = new Project("Alpha", "Описание", null);
        ReflectionTestUtils.setField(project, "id", PROJECT_ID);
        ReflectionTestUtils.setField(project, "createdAt", CREATED_AT);
        return project;
    }
}
