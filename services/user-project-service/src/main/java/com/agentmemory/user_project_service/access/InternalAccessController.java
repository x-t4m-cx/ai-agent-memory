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
import com.agentmemory.user_project_service.entity.enums.RoleName;
import com.agentmemory.user_project_service.repository.AgentProjectRepository;
import com.agentmemory.user_project_service.repository.AgentRepository;
import com.agentmemory.user_project_service.security.SessionAuthenticator;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Внутренний API проверки доступа для других микросервисов.
 *
 * <p>
 * Защищён фильтром {@code InternalApiKeyFilter} и ролью INTERNAL; в ответах отсутствуют пароли, хэши и открытые
 * API-ключи.
 */
@RestController
@RequestMapping("/api/v1/internal")
public class InternalAccessController {

    private final AccessControlService accessControlService;
    private final AgentRepository agentRepository;
    private final AgentProjectRepository agentProjectRepository;
    private final SessionAuthenticator sessionAuthenticator;

    public InternalAccessController(AccessControlService accessControlService, AgentRepository agentRepository,
            AgentProjectRepository agentProjectRepository, SessionAuthenticator sessionAuthenticator) {
        this.accessControlService = accessControlService;
        this.agentRepository = agentRepository;
        this.agentProjectRepository = agentProjectRepository;
        this.sessionAuthenticator = sessionAuthenticator;
    }

    @PostMapping("/access/users")
    public AccessCheckResponse checkUserAccess(@Valid @RequestBody UserAccessRequest request) {
        boolean allowed = accessControlService.canUserAccessProject(request.getUserId(), request.getProjectId());
        return new AccessCheckResponse(allowed);
    }

    @PostMapping("/access/agents")
    public AgentAccessResponse checkAgentAccess(@Valid @RequestBody AgentAccessRequest request) {
        Optional<UUID> agentId = accessControlService.authenticateAgent(request.getApiKey());
        boolean allowed = agentId.map(id -> accessControlService.canAgentAccessProject(id, request.getProjectId()))
                .orElse(false);
        return new AgentAccessResponse(allowed, agentId.orElse(null));
    }

    @GetMapping("/users/{userId}/projects")
    public ProjectIdsResponse listUserProjects(@PathVariable UUID userId) {
        return new ProjectIdsResponse(accessControlService.listAccessibleProjectIds(userId));
    }

    @PostMapping("/agents/authenticate")
    public AgentAuthenticateResponse authenticateAgent(@Valid @RequestBody AgentAuthenticateRequest request) {
        Optional<UUID> agentId = accessControlService.authenticateAgent(request.getApiKey());
        if (agentId.isEmpty()) {
            return AgentAuthenticateResponse.inactive();
        }
        Optional<Agent> agent = agentRepository.findById(agentId.get());
        if (agent.isEmpty()) {
            return AgentAuthenticateResponse.inactive();
        }
        List<UUID> projectIds = agentProjectRepository.findAllByAgent_Id(agentId.get()).stream()
                .map(agentProject -> agentProject.getProject().getId()).toList();
        return new AgentAuthenticateResponse(true, agentId.get(), agent.get().getName(), projectIds);
    }

    @PostMapping("/sessions/introspect")
    public SessionIntrospectResponse introspectSession(@Valid @RequestBody SessionIntrospectRequest request) {
        return sessionAuthenticator.authenticate(request.getToken())
                .map(user -> new SessionIntrospectResponse(true, user.getId(), user.getLogin(),
                        user.getRoles().stream().map(RoleName::name).sorted().toList()))
                .orElseGet(SessionIntrospectResponse::inactive);
    }
}
