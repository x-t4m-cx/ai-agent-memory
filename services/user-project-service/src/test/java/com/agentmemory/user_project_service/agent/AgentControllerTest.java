package com.agentmemory.user_project_service.agent;

import com.agentmemory.user_project_service.agent.dto.AgentCreateRequest;
import com.agentmemory.user_project_service.agent.dto.AgentCreatedResponse;
import com.agentmemory.user_project_service.agent.dto.AgentResponse;
import com.agentmemory.user_project_service.agent.dto.AttachAgentRequest;
import com.agentmemory.user_project_service.entity.enums.RoleName;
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

class AgentControllerTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID PROJECT_ID = UUID.randomUUID();
    private static final UUID AGENT_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private final AgentService agentService = mock(AgentService.class);
    private final AgentController controller = new AgentController(agentService);
    private final AuthenticatedUser developer = new AuthenticatedUser(USER_ID, "dev", Set.of(RoleName.DEVELOPER));

    @Test
    void shouldCreateAgentWithCreatedStatus() {
        AgentCreateRequest request = new AgentCreateRequest("Bot", "Описание");
        AgentCreatedResponse created = new AgentCreatedResponse(agentResponse(), "raw-api-key");
        when(agentService.create(request, developer)).thenReturn(created);

        ResponseEntity<AgentCreatedResponse> result = controller.create(request, developer);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(result.getBody()).isSameAs(created);
    }

    @Test
    void shouldReturnOwnAgents() {
        AgentResponse response = agentResponse();
        when(agentService.listMine(developer)).thenReturn(List.of(response));

        assertThat(controller.listMine(developer)).containsExactly(response);
    }

    @Test
    void shouldReturnProjectAgents() {
        AgentResponse response = agentResponse();
        when(agentService.listProjectAgents(PROJECT_ID, developer)).thenReturn(List.of(response));

        assertThat(controller.listProjectAgents(PROJECT_ID, developer)).containsExactly(response);
    }

    @Test
    void shouldAttachAgentWithCreatedStatus() {
        AttachAgentRequest request = new AttachAgentRequest(AGENT_ID);
        AgentResponse response = agentResponse();
        when(agentService.attach(PROJECT_ID, AGENT_ID, developer)).thenReturn(response);

        ResponseEntity<AgentResponse> result = controller.attach(PROJECT_ID, request, developer);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(result.getBody()).isSameAs(response);
    }

    @Test
    void shouldDetachAgentWithNoContentStatus() {
        ResponseEntity<Void> result = controller.detach(PROJECT_ID, AGENT_ID, developer);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(agentService).detach(PROJECT_ID, AGENT_ID, developer);
    }

    private static AgentResponse agentResponse() {
        return new AgentResponse(AGENT_ID, "Bot", "Описание", "abcdefghijkl", NOW, NOW, USER_ID);
    }
}
