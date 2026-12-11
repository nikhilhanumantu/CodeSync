package com.codesync.service;

import com.codesync.dto.ExecutionDto;
import com.codesync.execution.DockerExecutionEngine;
import com.codesync.execution.ExecutionResult;
import com.codesync.execution.JavaExecutionEngine;
import com.codesync.execution.JavaSourceUtils;
import com.codesync.execution.SafeLocalExecutionEngine;
import com.codesync.execution.WandboxExecutionEngine;
import com.codesync.language.LanguageDefinition;
import com.codesync.language.LanguageDetector;
import com.codesync.model.ExecutionJob;
import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import com.codesync.model.User;
import com.codesync.repository.ExecutionJobRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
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
    private final LanguageDetector languageDetector;

    // Active process tracking for immediate cancellation / SIGKILL
    private final Map<Long, Process> activeProcesses = new ConcurrentHashMap<>();

    private final ExecutorService asyncExecutionPool = Executors.newCachedThreadPool(new ThreadFactory() {
        private int count = 1;

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "codesync-async-exec-" + count++);
            t.setDaemon(true);
            return t;
        }
    });

    @Value("${codesync.execution.timeout-seconds:15}")
    private long timeoutSeconds;

    @Value("${codesync.execution.work-dir:./temp_execution}")
    private String baseWorkDir;

    @Value("${codesync.execution.runner:wandbox}")
    private String configuredRunner;

    public ExecutionService(ExecutionJobRepository jobRepository, ProjectService projectService,
                            FileService fileService, WandboxExecutionEngine wandboxEngine,
                            DockerExecutionEngine dockerEngine, SafeLocalExecutionEngine localEngine,
                            ActivityLogService activityLogService, LanguageDetector languageDetector) {
        this.jobRepository = jobRepository;
        this.projectService = projectService;
        this.fileService = fileService;
        this.wandboxEngine = wandboxEngine;
        this.dockerEngine = dockerEngine;
        this.localEngine = localEngine;
        this.activityLogService = activityLogService;
        this.languageDetector = languageDetector;
    }

    public JavaExecutionEngine selectEngine() {
        return selectEngine("java");
    }

    public JavaExecutionEngine selectEngine(String languageId) {
        if ("docker".equalsIgnoreCase(configuredRunner) && dockerEngine.isAvailable() && dockerEngine.supportsLanguage(languageId)) {
            return dockerEngine;
        }
        if ("local".equalsIgnoreCase(configuredRunner) && localEngine.supportsLanguage(languageId)) {
            return localEngine;
        }
        if ("wandbox".equalsIgnoreCase(configuredRunner) && wandboxEngine.isAvailable() && wandboxEngine.supportsLanguage(languageId)) {
            return wandboxEngine;
        }
        if (wandboxEngine.isAvailable() && wandboxEngine.supportsLanguage(languageId)) {
            return wandboxEngine;
        }
        if (dockerEngine.isAvailable() && dockerEngine.supportsLanguage(languageId)) {
            return dockerEngine;
        }
        if (localEngine.supportsLanguage(languageId)) {
            return localEngine;
        }
        return wandboxEngine;
    }

    public ExecutionDto.ExecutionResultResponse compileAndRun(ExecutionDto.RunCodeRequest request, User user) {
        Project project = projectService.getProjectById(request.getProjectId());
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        validateRequestPaths(request);

        String languageId = resolveLanguageForRequest(request, project).getId();
        JavaExecutionEngine engine = selectEngine(languageId);
        ExecutionJob job = createRunningJob(project, user, request, engine);
        return executePreparedJob(job, project, request, user, engine, languageId);
    }

    public ExecutionJob startAsyncExecution(ExecutionDto.RunCodeRequest request, User user) {
        Project project = projectService.getProjectById(request.getProjectId());
        projectService.checkPermission(project, user, com.codesync.model.Role.EDITOR);

        validateRequestPaths(request);

        String languageId = resolveLanguageForRequest(request, project).getId();
        JavaExecutionEngine engine = selectEngine(languageId);
        ExecutionJob job = createRunningJob(project, user, request, engine);
        asyncExecutionPool.submit(() -> executePreparedJob(job, project, request, user, engine, languageId));
        return job;
    }

    private LanguageDefinition resolveLanguageForRequest(ExecutionDto.RunCodeRequest request, Project project) {
        Set<String> allPaths = new LinkedHashSet<>();
        if (request.getProjectFiles() != null) {
            allPaths.addAll(request.getProjectFiles().keySet());
        }
        if (languageDetector.needsProjectPathsForDetection(request.getEntryFile(), request.getLanguage())) {
            allPaths.addAll(fileService.getFilePathsForProject(project));
        }
        String projectDefaultLanguage = inferProjectDefaultLanguage(allPaths);
        return languageDetector.detect(request.getEntryFile(), request.getLanguage(), allPaths, projectDefaultLanguage);
    }

    private String inferProjectDefaultLanguage(Set<String> allPaths) {
        if (allPaths == null || allPaths.isEmpty()) {
            return "java";
        }
        boolean hasCargo = false, hasGoMod = false, hasCsproj = false, hasCmake = false;
        boolean hasMakefile = false, hasRequirements = false, hasPom = false;
        boolean hasCSource = false, hasPySource = false, hasCppSource = false, hasRsSource = false;
        boolean hasGoSource = false, hasCsSource = false;

        for (String raw : allPaths) {
            if (raw == null) continue;
            String lower = raw.toLowerCase(java.util.Locale.ROOT);
            String base = lower.contains("/") ? lower.substring(lower.lastIndexOf('/') + 1) : lower;
            if ("cargo.toml".equals(base)) hasCargo = true;
            else if ("go.mod".equals(base)) hasGoMod = true;
            else if (base.endsWith(".csproj")) hasCsproj = true;
            else if ("cmakelists.txt".equals(base)) hasCmake = true;
            else if ("makefile".equals(base)) hasMakefile = true;
            else if ("requirements.txt".equals(base)) hasRequirements = true;
            else if ("pom.xml".equals(base)) hasPom = true;

            if (base.endsWith(".c")) hasCSource = true;
            else if (base.endsWith(".py")) hasPySource = true;
            else if (base.endsWith(".cpp") || base.endsWith(".cc") || base.endsWith(".cxx")) hasCppSource = true;
            else if (base.endsWith(".rs")) hasRsSource = true;
            else if (base.endsWith(".go")) hasGoSource = true;
            else if (base.endsWith(".cs")) hasCsSource = true;
        }

        if (hasCargo) return "rust";
        if (hasGoMod) return "go";
        if (hasCsproj) return "csharp";
        if (hasCmake) return "cpp";
        if (hasMakefile && hasCSource) return "c";
        if (hasRequirements || (hasPySource && !hasPom)) return "python";
        if (hasPom) return "java";
        if (hasCppSource) return "cpp";
        if (hasCSource) return "c";
        if (hasRsSource) return "rust";
        if (hasGoSource) return "go";
        if (hasCsSource) return "csharp";
        return "java";
    }

    private ExecutionJob createRunningJob(Project project, User user, ExecutionDto.RunCodeRequest request,
                                        JavaExecutionEngine engine) {
        ExecutionJob job = new ExecutionJob(project, user, request.getEntryFile(), engine.getRunnerName());
        job.setStatus("RUNNING");
        job.setStartedAt(LocalDateTime.now());
        return jobRepository.save(job);
    }

    private void validateRequestPaths(ExecutionDto.RunCodeRequest request) {
        Path dummyBase = Paths.get(baseWorkDir, "validate").toAbsolutePath().normalize();
        resolveSafePath(dummyBase, request.getEntryFile());
        if (request.getProjectFiles() != null) {
            for (String relativePath : request.getProjectFiles().keySet()) {
                if (relativePath != null) {
                    resolveSafePath(dummyBase, relativePath);
                }
            }
        }
    }

    private Path resolveSafePath(Path baseDir, String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            throw new IllegalArgumentException("File path cannot be blank");
        }
        String normalizedInput = relativePath.replace('\\', '/').trim();
        if (normalizedInput.startsWith("/") || Paths.get(normalizedInput).isAbsolute()
                || Paths.get(relativePath.trim()).isAbsolute()) {
            throw new IllegalArgumentException("Absolute paths are not allowed: " + relativePath);
        }
        Path normalizedBase = baseDir.toAbsolutePath().normalize();
        Path resolved = normalizedBase.resolve(normalizedInput).normalize();
        if (!resolved.startsWith(normalizedBase)) {
            throw new IllegalArgumentException("Invalid file path outside workspace boundary: " + relativePath);
        }
        return resolved;
    }

    private ExecutionDto.ExecutionResultResponse executePreparedJob(ExecutionJob job, Project project,
                                                                    ExecutionDto.RunCodeRequest request,
                                                                    User user, JavaExecutionEngine engine,
                                                                    String languageId) {
        final Long jobId = job.getId();

        // 1. Prepare isolated workspace directory for this execution run
        Path projectExecDir = Paths.get(baseWorkDir, "run_" + jobId).toAbsolutePath().normalize();
        try {
            Files.createDirectories(projectExecDir);

            // Export existing project files to the execution sandbox directory
            List<ProjectFile> files = fileService.getFilesForProject(project);
            Map<String, String> persistedContentByPath = new HashMap<>();
            for (ProjectFile file : files) {
                Path targetPath = resolveSafePath(projectExecDir, file.getPath());
                if (Boolean.TRUE.equals(file.getIsDirectory())) {
                    Files.createDirectories(targetPath);
                } else {
                    if (targetPath.getParent() != null) {
                        Files.createDirectories(targetPath.getParent());
                    }
                    String contentToWrite = file.getContent() != null ? file.getContent() : "";
                    if (file.getPath() != null) {
                        persistedContentByPath.put(file.getPath(), contentToWrite);
                    }
                    Files.writeString(targetPath, contentToWrite, StandardCharsets.UTF_8);
                }
            }

            // Apply all client-provided active project files & persist only changed/new files
            if (request.getProjectFiles() != null && !request.getProjectFiles().isEmpty()) {
                for (var entry : request.getProjectFiles().entrySet()) {
                    String relativePath = entry.getKey();
                    String code = entry.getValue();
                    if (relativePath != null && code != null) {
                        Path targetPath = resolveSafePath(projectExecDir, relativePath);
                        if (targetPath.getParent() != null) {
                            Files.createDirectories(targetPath.getParent());
                        }
                        Files.writeString(targetPath, code, StandardCharsets.UTF_8);
                        String cleanRel = relativePath.replace('\\', '/').trim();
                        if (!Objects.equals(persistedContentByPath.get(cleanRel), code)) {
                            try {
                                fileService.saveOrUpdateFile(project, relativePath, code);
                                persistedContentByPath.put(cleanRel, code);
                            } catch (Exception ignored) {}
                        }
                    }
                }
            }

            // Ensure sourceCode is placed in sandbox directory without overwriting unrelated language files
            if (request.getSourceCode() != null) {
                String source = request.getSourceCode();
                Path validatedEntry = resolveSafePath(projectExecDir, request.getEntryFile());

                if ("java".equals(languageId)) {
                    String pkg = JavaSourceUtils.extractPackageName(source);

                    String fileName = "Main.java";
                    if (validatedEntry.getFileName() != null && validatedEntry.getFileName().toString().endsWith(".java")) {
                        fileName = validatedEntry.getFileName().toString();
                    }

                    boolean isStandaloneSnippet =
                            (request.getProjectFiles() == null || request.getProjectFiles().isEmpty()) && pkg.isEmpty();

                    Path targetFile;
                    if (!pkg.isEmpty()) {
                        // Packaged source (e.g. IDE project build)
                        Path pkgDir = resolveSafePath(projectExecDir, "src/main/java/" + pkg.replace('.', '/'));
                        Files.createDirectories(pkgDir);
                        targetFile = resolveSafePath(pkgDir, fileName);
                        try { Files.deleteIfExists(projectExecDir.resolve("src/main/java/Main.java")); } catch (Exception ignored) {}
                        try { Files.deleteIfExists(projectExecDir.resolve("Main.java")); } catch (Exception ignored) {}
                    } else if (isStandaloneSnippet) {
                        // Flat / default package source (e.g. Java Lab standalone exercises)
                        try (Stream<Path> s = Files.walk(projectExecDir)) {
                            s.filter(p -> p.toString().endsWith(".java"))
                             .forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
                        }
                        Path mainDir = resolveSafePath(projectExecDir, "src/main/java");
                        Files.createDirectories(mainDir);
                        targetFile = resolveSafePath(mainDir, fileName);
                    } else {
                        // Default-package multi-file IDE project: preserve sibling .java files
                        targetFile = validatedEntry;
                        if (targetFile.getParent() != null) {
                            Files.createDirectories(targetFile.getParent());
                        }
                    }

                    Files.writeString(targetFile, source, StandardCharsets.UTF_8);

                    // Only persist to DB if this is a packaged project file whose content actually changed
                    if (!pkg.isEmpty()) {
                        String relativePath = projectExecDir.relativize(targetFile).toString().replace('\\', '/');
                        if (!Objects.equals(persistedContentByPath.get(relativePath), source)) {
                            try {
                                fileService.saveOrUpdateFile(project, relativePath, source);
                            } catch (Exception ignored) {}
                        }
                    }
                } else {
                    if (validatedEntry.getParent() != null) {
                        Files.createDirectories(validatedEntry.getParent());
                    }
                    Files.writeString(validatedEntry, source, StandardCharsets.UTF_8);
                }
            }

            // 2. Execute code in isolated process/container (never in the Spring Boot JVM)
            ExecutionResult result = engine.runProject(
                    jobId,
                    projectExecDir.toString(),
                    request.getEntryFile(),
                    languageId,
                    request.getStandardInput(),
                    timeoutSeconds,
                    proc -> activeProcesses.put(jobId, proc)
            );

            // If Wandbox encountered container/network/timeout limits and local toolchain exists for this language, fail over cleanly
            if (engine == wandboxEngine && shouldFallbackFromWandbox(result) && localEngine.supportsLanguage(languageId)) {
                result = localEngine.runProject(
                        jobId,
                        projectExecDir.toString(),
                        request.getEntryFile(),
                        languageId,
                        request.getStandardInput(),
                        timeoutSeconds,
                        proc -> activeProcesses.put(jobId, proc)
                );
                job.setRunnerType(result.getRunnerType() != null ? result.getRunnerType() : localEngine.getRunnerName());
            }

            // Re-fetch job to check if it was cancelled while running
            ExecutionJob latest = jobRepository.findById(jobId).orElse(job);
            if (!"CANCELLED".equals(latest.getStatus())) {
                job.setStatus(result.getStatus());
                job.setExitCode(result.getExitCode());
                job.setStdout(result.getStdout());
                job.setStderr(result.getStderr());
                job.setExecutionDurationMs(result.getDurationMs());
                job.setCompletedAt(LocalDateTime.now());
                job = jobRepository.save(job);

                activityLogService.logActivity(project, user, "CODE_EXECUTED",
                        "Compiled & ran " + request.getEntryFile() + " (" + result.getStatus() + ", " + result.getDurationMs() + "ms)");
            } else {
                job = latest;
            }

            ExecutionDto.ExecutionResultResponse resp = new ExecutionDto.ExecutionResultResponse(
                    job.getId(),
                    job.getStatus(),
                    job.getExitCode(),
                    job.getStdout(),
                    job.getStderr(),
                    job.getExecutionDurationMs(),
                    job.getRunnerType(),
                    result.getSecurityNotice()
            );
            resp.setLanguage(languageId);
            return resp;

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

    public ExecutionJob cancelJob(Long jobId, User user) {
        ExecutionJob job = getJobById(jobId);
        projectService.checkPermission(job.getProject(), user, com.codesync.model.Role.EDITOR);

        if (!"RUNNING".equals(job.getStatus()) && !"QUEUED".equals(job.getStatus())) {
            throw new IllegalArgumentException("Execution job #" + jobId + " is not currently active (" + job.getStatus() + ")");
        }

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

    public List<ExecutionJob> getExecutionHistory(Long projectId, User user) {
        Project project = projectService.getProjectById(projectId);
        projectService.checkPermission(project, user, com.codesync.model.Role.VIEWER);
        return jobRepository.findByProjectOrderByCreatedAtDesc(project);
    }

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
