package com.agentmemory.user_project_service.agent;

import com.agentmemory.user_project_service.agent.dto.AgentCreateRequest;
import com.agentmemory.user_project_service.agent.dto.AgentCreatedResponse;
import com.agentmemory.user_project_service.agent.dto.AgentResponse;
import com.agentmemory.user_project_service.agent.dto.AttachAgentRequest;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST-эндпоинты управления ИИ-агентами и их привязками к проектам.
 */
@RestController
@RequestMapping("/api/v1")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @PostMapping("/agents")
    public ResponseEntity<AgentCreatedResponse> create(@Valid @RequestBody AgentCreateRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        AgentCreatedResponse response = agentService.create(request, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/agents")
    public List<AgentResponse> listMine(@AuthenticationPrincipal AuthenticatedUser user) {
        return agentService.listMine(user);
    }

    @GetMapping("/projects/{projectId}/agents")
    public List<AgentResponse> listProjectAgents(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        return agentService.listProjectAgents(projectId, user);
    }

    @PostMapping("/projects/{projectId}/agents")
    public ResponseEntity<AgentResponse> attach(@PathVariable UUID projectId,
            @Valid @RequestBody AttachAgentRequest request, @AuthenticationPrincipal AuthenticatedUser user) {
        AgentResponse response = agentService.attach(projectId, request.getAgentId(), user);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/projects/{projectId}/agents/{agentId}")
    public ResponseEntity<Void> detach(@PathVariable UUID projectId, @PathVariable UUID agentId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        agentService.detach(projectId, agentId, user);
        return ResponseEntity.noContent().build();
    }
}
