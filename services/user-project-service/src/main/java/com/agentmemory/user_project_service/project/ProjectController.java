package com.agentmemory.user_project_service.project;

import com.agentmemory.user_project_service.project.dto.MemberResponse;
import com.agentmemory.user_project_service.project.dto.ProjectMemberRequest;
import com.agentmemory.user_project_service.project.dto.ProjectRequest;
import com.agentmemory.user_project_service.project.dto.ProjectResponse;
import com.agentmemory.user_project_service.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST-эндпоинты управления проектами и участниками.
 */
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public List<ProjectResponse> listAccessible(@AuthenticationPrincipal AuthenticatedUser user) {
        return projectService.listAccessible(user);
    }

    @PostMapping
    public ResponseEntity<ProjectResponse> create(@Valid @RequestBody ProjectRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        ProjectResponse response = projectService.create(request, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{projectId}")
    public ProjectResponse get(@PathVariable UUID projectId, @AuthenticationPrincipal AuthenticatedUser user) {
        return projectService.get(projectId, user);
    }

    @PutMapping("/{projectId}")
    public ProjectResponse update(@PathVariable UUID projectId, @Valid @RequestBody ProjectRequest request,
            @AuthenticationPrincipal AuthenticatedUser user) {
        return projectService.update(projectId, request, user);
    }

    @DeleteMapping("/{projectId}")
    public ResponseEntity<Void> delete(@PathVariable UUID projectId, @AuthenticationPrincipal AuthenticatedUser user) {
        projectService.delete(projectId, user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{projectId}/members")
    public List<MemberResponse> listMembers(@PathVariable UUID projectId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        return projectService.listMembers(projectId, user);
    }

    @PostMapping("/{projectId}/members")
    public ResponseEntity<MemberResponse> addMember(@PathVariable UUID projectId,
            @Valid @RequestBody ProjectMemberRequest request, @AuthenticationPrincipal AuthenticatedUser user) {
        MemberResponse response = projectService.addMember(projectId, request.getUserId(), user);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/{projectId}/members/{userId}")
    public ResponseEntity<Void> removeMember(@PathVariable UUID projectId, @PathVariable UUID userId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        projectService.removeMember(projectId, userId, user);
        return ResponseEntity.noContent().build();
    }
}
