package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.ExecutionDto;
import com.codesync.dto.ProjectRunConfiguration;
import com.codesync.model.ExecutionJob;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.ExecutionService;
import com.codesync.service.ProjectService;
import com.codesync.service.RunConfigurationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/execution")
public class ExecutionController {

    private final ExecutionService executionService;
    private final AuthService authService;
    private final ProjectService projectService;
    private final RunConfigurationService runConfigurationService;

    public ExecutionController(ExecutionService executionService,
                               AuthService authService,
                               ProjectService projectService,
                               RunConfigurationService runConfigurationService) {
        this.executionService = executionService;
        this.authService = authService;
        this.projectService = projectService;
        this.runConfigurationService = runConfigurationService;
    }

    @PostMapping("/run")
    public ResponseEntity<ApiResponse<ExecutionDto.ExecutionResultResponse>> runCode(
            @Valid @RequestBody ExecutionDto.RunCodeRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        ExecutionDto.ExecutionResultResponse result = executionService.compileAndRun(request, user);
        return ResponseEntity.ok(ApiResponse.success(result, "Code execution complete"));
    }

    @PostMapping("/run-async")
    public ResponseEntity<ApiResponse<ExecutionJob>> runCodeAsync(
            @Valid @RequestBody ExecutionDto.RunCodeRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        ExecutionJob job = executionService.startAsyncExecution(request, user);
        return ResponseEntity.ok(ApiResponse.success(job, "Execution job started"));
    }

    @PostMapping("/compile")
    public ResponseEntity<ApiResponse<ExecutionDto.ExecutionResultResponse>> compileCode(
            @Valid @RequestBody ExecutionDto.RunCodeRequest request) {
        return runCode(request);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<ExecutionJob>> cancelJob(@PathVariable Long id) {
        User user = authService.getCurrentAuthenticatedUser();
        ExecutionJob job = executionService.cancelJob(id, user);
        return ResponseEntity.ok(ApiResponse.success(job, "Execution job cancelled successfully"));
    }

    @GetMapping("/project/{projectId}")
    public ResponseEntity<ApiResponse<List<ExecutionJob>>> getExecutionHistory(@PathVariable Long projectId) {
        User user = authService.getCurrentAuthenticatedUser();
        List<ExecutionJob> history = executionService.getExecutionHistory(projectId, user);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ExecutionJob>> getJob(@PathVariable Long id) {
        User user = authService.getCurrentAuthenticatedUser();
        ExecutionJob job = executionService.getJobById(id);
        projectService.checkPermission(job.getProject(), user, Role.VIEWER);
        return ResponseEntity.ok(ApiResponse.success(job));
    }

    @GetMapping("/configs/{projectId}")
    public ResponseEntity<ApiResponse<List<ProjectRunConfiguration>>> getRunConfigs(@PathVariable Long projectId) {
        User user = authService.getCurrentAuthenticatedUser();
        return ResponseEntity.ok(ApiResponse.success(runConfigurationService.getConfigurations(projectId, user)));
    }

    @PostMapping("/configs/{projectId}")
    public ResponseEntity<ApiResponse<List<ProjectRunConfiguration>>> saveRunConfig(
            @PathVariable Long projectId,
            @Valid @RequestBody ProjectRunConfiguration config) {
        User user = authService.getCurrentAuthenticatedUser();
        List<ProjectRunConfiguration> updated = runConfigurationService.saveConfiguration(projectId, config, user);
        return ResponseEntity.ok(ApiResponse.success(updated, "Run configuration saved to .codesync/launch.json"));
    }

    @DeleteMapping("/configs/{projectId}")
    public ResponseEntity<ApiResponse<List<ProjectRunConfiguration>>> deleteRunConfig(
            @PathVariable Long projectId,
            @RequestParam String name) {
        User user = authService.getCurrentAuthenticatedUser();
        List<ProjectRunConfiguration> updated = runConfigurationService.deleteConfiguration(projectId, name, user);
        return ResponseEntity.ok(ApiResponse.success(updated, "Run configuration deleted"));
    }
}
