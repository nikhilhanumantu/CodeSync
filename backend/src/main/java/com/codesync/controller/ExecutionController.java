package com.codesync.controller;

import com.codesync.dto.ApiResponse;
import com.codesync.dto.ExecutionDto;
import com.codesync.model.ExecutionJob;
import com.codesync.model.User;
import com.codesync.service.AuthService;
import com.codesync.service.ExecutionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/execution")
public class ExecutionController {

    private final ExecutionService executionService;
    private final AuthService authService;

    public ExecutionController(ExecutionService executionService, AuthService authService) {
        this.executionService = executionService;
        this.authService = authService;
    }

    @PostMapping("/run")
    public ResponseEntity<ApiResponse<ExecutionDto.ExecutionResultResponse>> runCode(
            @Valid @RequestBody ExecutionDto.RunCodeRequest request) {
        User user = authService.getCurrentAuthenticatedUser();
        ExecutionDto.ExecutionResultResponse result = executionService.compileAndRun(request, user);
        return ResponseEntity.ok(ApiResponse.success(result, "Code execution complete"));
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
        ExecutionJob job = executionService.getJobById(id);
        return ResponseEntity.ok(ApiResponse.success(job));
    }
}
