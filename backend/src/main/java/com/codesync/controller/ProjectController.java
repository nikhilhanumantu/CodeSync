package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.ProjectDto;
import com.codesync.model.Project;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;
    private final AuthService authService;

    public ProjectController(ProjectService projectService, AuthService authService) {
        this.projectService = projectService;
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ProjectDto.ProjectResponse>>> listProjects() {
        User user = authService.getCurrentAuthenticatedUser();
        List<Project> projects = projectService.getAccessibleProjects(user);
        List<ProjectDto.ProjectResponse> response = projects.stream()
                .map(projectService::toResponse)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/shared")
    public ResponseEntity<ApiResponse<List<ProjectDto.ProjectResponse>>> listSharedProjects() {
        User user = authService.getCurrentAuthenticatedUser();
        List<Project> projects = projectService.getSharedWithMeProjects(user);
        List<ProjectDto.ProjectResponse> response = projects.stream()
                .map(projectService::toResponse)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProjectDto.ProjectResponse>> createProject(@Valid @RequestBody ProjectDto.CreateProjectRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.createProject(request, user);
        return ResponseEntity.ok(ApiResponse.success(projectService.toResponse(project), "Project created successfully"));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectDto.ProjectResponse>> getProject(@PathVariable Long id) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.getProjectById(id);
        projectService.checkPermission(project, user, Role.VIEWER);
        return ResponseEntity.ok(ApiResponse.success(projectService.toResponse(project)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectDto.ProjectResponse>> updateProject(
            @PathVariable Long id, @RequestBody ProjectDto.UpdateProjectRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.updateProject(id, request, user);
        return ResponseEntity.ok(ApiResponse.success(projectService.toResponse(project), "Project updated successfully"));
    }

    @PutMapping("/{id}/archive")
    public ResponseEntity<ApiResponse<ProjectDto.ProjectResponse>> archiveProject(
            @PathVariable Long id, @RequestParam(defaultValue = "true") Boolean archive) {
        User user = authService.getCurrentAuthenticatedUser();
        Project project = projectService.archiveProject(id, archive, user);
        return ResponseEntity.ok(ApiResponse.success(projectService.toResponse(project),
                Boolean.TRUE.equals(archive) ? "Project archived successfully" : "Project restored successfully"));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteProject(@PathVariable Long id) {
        User user = authService.getCurrentAuthenticatedUser();
        projectService.deleteProject(id, user);
        return ResponseEntity.ok(ApiResponse.success(null, "Project deleted successfully"));
    }

    @PostMapping("/{id}/collaborators")
    public ResponseEntity<ApiResponse<Void>> addCollaborator(
            @PathVariable Long id, @Valid @RequestBody ProjectDto.AddMemberRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        projectService.addCollaborator(id, request, user);
        return ResponseEntity.ok(ApiResponse.success(null, "Collaborator added successfully"));
    }

    @PutMapping("/{id}/collaborators/{userId}")
    public ResponseEntity<ApiResponse<Void>> updateCollaboratorRole(
            @PathVariable Long id, @PathVariable Long userId, @RequestBody Map<String, String> body) {
        User user = authService.getCurrentAuthenticatedUser();
        String roleStr = body.getOrDefault("role", "EDITOR");
        Role role = Role.valueOf(roleStr.toUpperCase());
        projectService.updateCollaboratorRole(id, userId, role, user);
        return ResponseEntity.ok(ApiResponse.success(null, "Collaborator role updated successfully"));
    }

    @DeleteMapping("/{id}/collaborators/{userId}")
    public ResponseEntity<ApiResponse<Void>> removeCollaborator(
            @PathVariable Long id, @PathVariable Long userId) {
        User user = authService.getCurrentAuthenticatedUser();
        projectService.removeCollaborator(id, userId, user);
        return ResponseEntity.ok(ApiResponse.success(null, "Collaborator removed successfully"));
    }
}
