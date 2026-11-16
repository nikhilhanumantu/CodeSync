package com.codesync.service;

import com.codesync.dto.ExecutionDto;
import com.codesync.execution.DockerExecutionEngine;
import com.codesync.execution.ExecutionResult;
import com.codesync.execution.JavaExecutionEngine;
import com.codesync.execution.SafeLocalExecutionEngine;
import com.codesync.execution.WandboxExecutionEngine;
import com.codesync.model.ExecutionJob;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.model.User;
import com.codesync.repository.ExecutionJobRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

@Service
public class ExecutionService {

    private final ExecutionJobRepository jobRepository;
    private final ProjectService projectService;
    private final FileService fileService;
    private final WandboxExecutionEngine wandboxEngine;
    private final DockerExecutionEngine dockerEngine;
    private final SafeLocalExecutionEngine localEngine;
    private final ActivityLogService activityLogService;

    // Active process tracking for immediate cancellation / SIGKILL
    private final Map<Long, Process> activeProcesses = new ConcurrentHashMap<>();

    @Value("${codesync.execution.timeout-seconds:15}")
    private long timeoutSeconds;

    @Value("${codesync.execution.work-dir:./temp_execution}")
    private String baseWorkDir;

    @Value("${codesync.execution.runner:wandbox}")
    private String configuredRunner;

    public ExecutionService(ExecutionJobRepository jobRepository, ProjectService projectService,
                            FileService fileService, WandboxExecutionEngine wandboxEngine,
                            DockerExecutionEngine dockerEngine, SafeLocalExecutionEngine localEngine,
                            ActivityLogService activityLogService) {
        this.jobRepository = jobRepository;
        this.projectService = projectService;
        this.fileService = fileService;
        this.wandboxEngine = wandboxEngine;
        this.dockerEngine = dockerEngine;
        this.localEngine = localEngine;
        this.activityLogService = activityLogService;
    }

    public JavaExecutionEngine selectEngine() {
        if ("docker".equalsIgnoreCase(configuredRunner) && dockerEngine.isAvailable()) {
            return dockerEngine;
        }
        if ("local".equalsIgnoreCase(configuredRunner) && localEngine.isAvailable()) {
            return localEngine;
        }
        if ("wandbox".equalsIgnoreCase(configuredRunner) && wandboxEngine.isAvailable()) {
            return wandboxEngine;
        }
        // Auto mode: prioritize Wandbox for optimal sandboxing and zero local config issues
        if (wandboxEngine.isAvailable()) {
            return wandboxEngine;
        }
        if (dockerEngine.isAvailable()) {
            return dockerEngine;
        }
        return localEngine;
    }

    public ExecutionDto.ExecutionResultResponse compileAndRun(ExecutionDto.RunCodeRequest request, User user) {
        Project project = projectService.getProjectById(request.getProjectId());
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        JavaExecutionEngine engine = selectEngine();
        ExecutionJob job = new ExecutionJob(project, user, request.getEntryFile(), engine.getRunnerName());
        job.setStatus("RUNNING");
        job.setStartedAt(LocalDateTime.now());
        job = jobRepository.save(job);
        final Long jobId = job.getId();

        // 1. Prepare isolated workspace directory for this execution run
        Path projectExecDir = Paths.get(baseWorkDir, "run_" + jobId);
        try {
            Files.createDirectories(projectExecDir);

            // Export existing project files to the execution sandbox directory
            List<ProjectFile> files = fileService.getFilesForProject(project);
            for (ProjectFile file : files) {
                Path targetPath = projectExecDir.resolve(file.getPath());
                if (Boolean.TRUE.equals(file.getIsDirectory())) {
                    Files.createDirectories(targetPath);
                } else {
                    Files.createDirectories(targetPath.getParent());
                    String contentToWrite = file.getContent() != null ? file.getContent() : "";
                    Files.writeString(targetPath, contentToWrite, StandardCharsets.UTF_8);
                }
            }

            // Apply all client-provided active project files & persist updates
            if (request.getProjectFiles() != null && !request.getProjectFiles().isEmpty()) {
                for (var entry : request.getProjectFiles().entrySet()) {
                    String relativePath = entry.getKey();
                    String code = entry.getValue();
                    if (relativePath != null && code != null) {
                        Path targetPath = projectExecDir.resolve(relativePath);
                        if (targetPath.getParent() != null) {
                            Files.createDirectories(targetPath.getParent());
                        }
                        Files.writeString(targetPath, code, StandardCharsets.UTF_8);
                        try {
                            fileService.saveOrUpdateFile(project, relativePath, code);
                        } catch (Exception ignored) {}
                    }
                }
            }

            // Ensure sourceCode is placed in sandbox directory
            if (request.getSourceCode() != null) {
                String source = request.getSourceCode();
                String pkg = "";
                for (String line : source.split("\n")) {
                    line = line.trim();
                    if (line.startsWith("package ") && line.endsWith(";")) {
                        pkg = line.substring(8, line.length() - 1).trim();
                        break;
                    }
                }

                // Determine file name from entryFile or class declaration
                String fileName = "Main.java";
                if (request.getEntryFile() != null && !request.getEntryFile().isBlank()) {
                    Path ef = Paths.get(request.getEntryFile());
                    if (ef.getFileName() != null && ef.getFileName().toString().endsWith(".java")) {
                        fileName = ef.getFileName().toString();
                    }
                }

                Path targetFile;
                if (!pkg.isEmpty()) {
                    // Packaged source (e.g. IDE project build)
                    Path pkgDir = projectExecDir.resolve("src/main/java/" + pkg.replace('.', '/'));
                    Files.createDirectories(pkgDir);
                    targetFile = pkgDir.resolve(fileName);
                    try { Files.deleteIfExists(projectExecDir.resolve("src/main/java/Main.java")); } catch (Exception ignored) {}
                    try { Files.deleteIfExists(projectExecDir.resolve("Main.java")); } catch (Exception ignored) {}
                } else {
                    // Flat / default package source (e.g. Java Lab standalone exercises)
                    // Remove conflicting package files so javac only compiles the standalone lab exercise
                    try (Stream<Path> s = Files.walk(projectExecDir)) {
                        s.filter(p -> p.toString().endsWith(".java"))
                         .forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
                    }
                    Path mainDir = projectExecDir.resolve("src/main/java");
                    Files.createDirectories(mainDir);
                    targetFile = mainDir.resolve(fileName);
                }

                Files.writeString(targetFile, source, StandardCharsets.UTF_8);

                // Only persist to DB if this is a packaged project file belonging to the project (never pollute DB with lab code)
                if (!pkg.isEmpty()) {
                    try {
                        String relativePath = projectExecDir.relativize(targetFile).toString().replace('\\', '/');
                        fileService.saveOrUpdateFile(project, relativePath, source);
                    } catch (Exception ignored) {}
                }
            }

            // 2. Execute code in isolated process/container (never in the Spring Boot JVM)
            ExecutionResult result = engine.runJavaProject(
                    jobId,
                    projectExecDir.toString(),
                    request.getEntryFile(),
                    request.getStandardInput(),
                    timeoutSeconds,
                    proc -> activeProcesses.put(jobId, proc)
            );

            // If Wandbox encountered public server network delay or container limits (OCI / crun / timeout), seamlessly fall back to local sandbox
            if (engine == wandboxEngine && shouldFallbackFromWandbox(result) && localEngine.isAvailable()) {
                result = localEngine.runJavaProject(
                        jobId,
                        projectExecDir.toString(),
                        request.getEntryFile(),
                        request.getStandardInput(),
                        timeoutSeconds,
                        proc -> activeProcesses.put(jobId, proc)
                );
            }

            // Re-fetch job to check if it was cancelled while running
            job = jobRepository.findById(jobId).orElse(job);
            if (!"CANCELLED".equals(job.getStatus())) {
                job.setStatus(result.getStatus());
                job.setExitCode(result.getExitCode());
                job.setStdout(result.getStdout());
                job.setStderr(result.getStderr());
                job.setExecutionDurationMs(result.getDurationMs());
                job.setCompletedAt(LocalDateTime.now());
                job = jobRepository.save(job);

                activityLogService.logActivity(project, user, "CODE_EXECUTED",
                        "Compiled & ran " + request.getEntryFile() + " (" + result.getStatus() + ", " + result.getDurationMs() + "ms)");
            }

            return new ExecutionDto.ExecutionResultResponse(
                    job.getId(),
                    job.getStatus(),
                    job.getExitCode(),
                    job.getStdout(),
                    job.getStderr(),
                    job.getExecutionDurationMs(),
                    job.getRunnerType(),
                    result.getSecurityNotice()
            );

        } catch (Exception e) {
            job = jobRepository.findById(jobId).orElse(job);
            if (!"CANCELLED".equals(job.getStatus())) {
                job.setStatus("FAILED");
                job.setStderr("Sandbox setup exception: " + e.getMessage());
                job.setCompletedAt(LocalDateTime.now());
                jobRepository.save(job);
            }

            return new ExecutionDto.ExecutionResultResponse(
                    job.getId(),
                    job.getStatus(),
                    1,
                    job.getStdout() != null ? job.getStdout() : "",
                    "Execution error: " + e.getMessage(),
                    0L,
                    engine.getRunnerName(),
                    "Sandbox exception"
            );
        } finally {
            activeProcesses.remove(jobId);
            // Clean up temporary files asynchronously
            try {
                deleteDirectoryRecursively(projectExecDir);
            } catch (Exception ignored) {}
        }
    }

    @Transactional
    public ExecutionJob cancelJob(Long jobId, User user) {
        ExecutionJob job = getJobById(jobId);
        projectService.checkPermission(job.getProject(), user, com.codesync.model.Role.EDITOR);

        // Abort Wandbox in-flight execution if active
        wandboxEngine.cancelJob(jobId);

        // Forcibly destroy active OS process
        Process process = activeProcesses.remove(jobId);
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
        }

        // Clean up container if Docker was used
        if ("DOCKER".equals(job.getRunnerType())) {
            try {
                new ProcessBuilder("docker", "kill", "codesync-job-" + jobId).start();
            } catch (Exception ignored) {}
        }

        job.setStatus("CANCELLED");
        job.setExitCode(137); // SIGKILL standard Linux exit code 128 + 9
        job.setCompletedAt(LocalDateTime.now());
        job.setStderr("Execution cancelled by user " + user.getUsername() + " (SIGKILL / forced termination).");
        ExecutionJob saved = jobRepository.save(job);

        activityLogService.logActivity(job.getProject(), user, "CODE_CANCELLED",
                "Cancelled execution job #" + jobId + " for " + job.getEntryFile());

        return saved;
    }

    @Transactional(readOnly = true)
    public List<ExecutionJob> getExecutionHistory(Long projectId, User user) {
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.VIEWER);
        return jobRepository.findByProjectOrderByCreatedAtDesc(project);
    }

    @Transactional(readOnly = true)
    public ExecutionJob getJobById(Long id) {
        return jobRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Execution job not found with id: " + id));
    }

    private boolean shouldFallbackFromWandbox(ExecutionResult result) {
        if (result == null) return true;
        if ("TIMED_OUT".equals(result.getStatus())) return true;
        if (result.getExitCode() == 126 || result.getExitCode() == -1) return true;
        String err = result.getStderr();
        if (err != null && !err.isEmpty()) {
            String lower = err.toLowerCase();
            if (lower.contains("crun") ||
                lower.contains("oci runtime error") ||
                lower.contains("resource temporarily unavailable") ||
                lower.contains("wandbox runner exception") ||
                lower.contains("http error") ||
                lower.contains("timed out") ||
                lower.contains("connection refused") ||
                lower.contains("sandbox setup exception")) {
                return true;
            }
        }
        return false;
    }

    private void deleteDirectoryRecursively(Path path) throws IOException {
        if (Files.exists(path)) {
            try (var stream = Files.walk(path)) {
                stream.sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> {
                            try { Files.deleteIfExists(p); } catch (Exception ignored) {}
                        });
            }
        }
    }
}
