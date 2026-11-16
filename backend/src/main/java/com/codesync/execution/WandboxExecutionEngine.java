package com.codesync.execution;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
public class WandboxExecutionEngine implements JavaExecutionEngine {

    private static final Logger log = LoggerFactory.getLogger(WandboxExecutionEngine.class);

    @Value("${codesync.execution.wandbox.compiler:openjdk-jdk-21+35}")
    private String compiler;

    @Value("${codesync.execution.wandbox.api-url:https://wandbox.org/api/compile.json}")
    private String apiUrl;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;
    private final Map<Long, CompletableFuture<?>> activeFutures = new ConcurrentHashMap<>();

    private volatile boolean cachedAvailable = true;
    private volatile long lastHealthCheckTime = 0;
    private static final long HEALTH_CHECK_INTERVAL_MS = 60_000; // Check health at most once per minute

    public WandboxExecutionEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public String getRunnerName() {
        return "WANDBOX";
    }

    @Override
    public boolean isAvailable() {
        long now = System.currentTimeMillis();
        if (now - lastHealthCheckTime < HEALTH_CHECK_INTERVAL_MS) {
            return cachedAvailable;
        }

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://wandbox.org/api/list.json"))
                    .timeout(Duration.ofSeconds(3))
                    .GET()
                    .build();
            HttpResponse<Void> resp = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            cachedAvailable = (resp.statusCode() == 200);
        } catch (Exception e) {
            log.warn("Wandbox health check ping failed: {}", e.getMessage());
            cachedAvailable = false;
        }
        lastHealthCheckTime = now;
        return cachedAvailable;
    }

    public void cancelJob(Long jobId) {
        if (jobId != null) {
            CompletableFuture<?> future = activeFutures.remove(jobId);
            if (future != null && !future.isDone()) {
                future.cancel(true);
                log.info("Wandbox execution job #{} successfully aborted upon user request.", jobId);
            }
        }
    }

    @Override
    public ExecutionResult runJavaProject(Long jobId, String workDir, String entryFile, String standardInput,
                                         long timeoutSeconds, Consumer<Process> onProcessStart) {
        long startTime = System.currentTimeMillis();
        Path rootPath = Paths.get(workDir);

        if (!Files.exists(rootPath)) {
            return new ExecutionResult("FAILED", 1, "", "Execution working directory does not exist: " + workDir,
                    0, getRunnerName(), "Wandbox Sandbox Validation Error");
        }

        try {
            // 1. Discover all .java files in the project workspace
            List<Path> javaFilePaths;
            try (Stream<Path> stream = Files.walk(rootPath)) {
                javaFilePaths = stream.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
            }

            if (javaFilePaths.isEmpty()) {
                return new ExecutionResult("FAILED", 1, "", "No Java source files found in workspace to compile.",
                        System.currentTimeMillis() - startTime, getRunnerName(), "Wandbox Cloud Sandbox");
            }

            // 2. Scan and prepare all files for Wandbox multi-file project mapping
            List<Map<String, String>> codesList = new ArrayList<>();
            String detectedMainClass = null;
            Path entryFilePath = (entryFile != null && !entryFile.isBlank()) ? rootPath.resolve(entryFile) : null;

            for (Path p : javaFilePaths) {
                String content = Files.readString(p, StandardCharsets.UTF_8);
                String pkg = extractPackageName(content);
                String fileName = p.getFileName().toString();
                String simpleClassName = fileName.endsWith(".java") ? fileName.substring(0, fileName.length() - 5) : fileName;
                String fullClassName = pkg.isEmpty() ? simpleClassName : pkg + "." + simpleClassName;

                // Relative path matching Java source folder structure (e.g., com/codesync/student/Main.java)
                String wandboxRelativePath = pkg.isEmpty() ? fileName : pkg.replace('.', '/') + "/" + fileName;

                if (content.contains("public static void main")) {
                    if (p.equals(entryFilePath)) {
                        detectedMainClass = fullClassName;
                    } else if (detectedMainClass == null) {
                        detectedMainClass = fullClassName;
                    }
                }

                // If in a package and declared non-public, ensure public so Wandbox runner proxy can access it
                String adjustedCode = content;
                if (!pkg.isEmpty() && !content.contains("public class " + simpleClassName)) {
                    adjustedCode = content.replaceFirst("\\bclass\\s+" + Pattern.quote(simpleClassName) + "\\b", "public class " + simpleClassName);
                }

                Map<String, String> fileMap = new HashMap<>();
                fileMap.put("file", wandboxRelativePath);
                fileMap.put("code", adjustedCode);
                codesList.add(fileMap);
            }

            if (detectedMainClass == null) {
                detectedMainClass = "Main";
            }

            // 3. Build top-level runner (prog.java) that delegates to the target main class
            StringBuilder runnerCode = new StringBuilder();
            runnerCode.append("class prog {\n");
            runnerCode.append("    public static void main(String[] args) throws Throwable {\n");
            runnerCode.append("        ").append(detectedMainClass).append(".main(args);\n");
            runnerCode.append("    }\n");
            runnerCode.append("}\n");

            // 4. Construct payload for Wandbox API
            Map<String, Object> payload = new HashMap<>();
            payload.put("compiler", compiler);
            payload.put("code", runnerCode.toString());
            payload.put("codes", codesList);
            payload.put("save", false);
            if (standardInput != null && !standardInput.isEmpty()) {
                payload.put("stdin", standardInput);
            }

            String jsonBody = objectMapper.writeValueAsString(payload);

            // Set a responsive timeout ceiling for the public Wandbox API (8 seconds)
            // If the public cloud node is queued or under heavy load, trigger instant local sandbox failover
            int waitSecs = 8;
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(waitSecs + 2))
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                    .build();

            CompletableFuture<HttpResponse<String>> future = httpClient.sendAsync(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (jobId != null) {
                activeFutures.put(jobId, future);
            }

            HttpResponse<String> response;
            try {
                response = future.get(waitSecs, TimeUnit.SECONDS);
            } catch (TimeoutException te) {
                future.cancel(true);
                long duration = System.currentTimeMillis() - startTime;
                return new ExecutionResult("TIMED_OUT", -1, "",
                        "Execution timed out after " + waitSecs + " seconds (Wandbox Cloud Sandbox queue delay).",
                        duration, getRunnerName(), "Wandbox Cloud Sandbox (Queue Delay)");
            } finally {
                if (jobId != null) {
                    activeFutures.remove(jobId);
                }
            }

            long duration = System.currentTimeMillis() - startTime;
            if (response.statusCode() != 200) {
                return new ExecutionResult("FAILED", 1, "",
                        "Wandbox API HTTP error: " + response.statusCode() + " - " + response.body(),
                        duration, getRunnerName(), "Wandbox API Error");
            }

            JsonNode root = objectMapper.readTree(response.body());
            String statusField = root.path("status").asText(null);
            String signalField = root.path("signal").asText(null);
            String compilerErr = root.path("compiler_error").asText("");
            String compilerMsg = root.path("compiler_message").asText("");
            String progOut = root.path("program_output").asText("");
            String progErr = root.path("program_error").asText("");
            String progMsg = root.path("program_message").asText("");

            int exitCode = 0;
            if (statusField != null && !statusField.isBlank()) {
                try {
                    exitCode = Integer.parseInt(statusField.trim());
                } catch (NumberFormatException e) {
                    exitCode = 1;
                }
            } else if (signalField != null && !signalField.isBlank()) {
                exitCode = 137;
            }

            String stdout = progOut;
            if (stdout.isEmpty() && (statusField == null || "0".equals(statusField)) && progErr.isEmpty()) {
                stdout = progMsg;
            }

            StringBuilder stderr = new StringBuilder();
            if (!compilerErr.isBlank()) {
                stderr.append(compilerErr);
            } else if (!compilerMsg.isBlank() && exitCode != 0 && stdout.isEmpty()) {
                stderr.append(compilerMsg);
            }

            if (!progErr.isBlank()) {
                if (stderr.length() > 0) stderr.append("\n");
                stderr.append(progErr);
            }

            String rawStderr = stderr.toString();
            // Clean internal proxy references to prog.java in stack trace frames
            String cleanStderr = rawStderr.replaceAll("(?m)^\\s+at prog\\.main\\(prog\\.java:\\d+\\)$\\R?", "").trim();

            String finalStatus;
            if (cleanStderr.contains("crun") || cleanStderr.contains("Resource temporarily unavailable") || cleanStderr.contains("OCI runtime error")) {
                exitCode = 126;
                finalStatus = "FAILED";
            } else if (exitCode == 0 && (signalField == null || signalField.isBlank())) {
                finalStatus = "COMPLETED";
            } else if ("Kill".equalsIgnoreCase(signalField) || "Term".equalsIgnoreCase(signalField) || duration >= timeoutSeconds * 1000) {
                finalStatus = "TIMED_OUT";
            } else {
                finalStatus = "FAILED";
            }

            return new ExecutionResult(
                    finalStatus,
                    exitCode,
                    stdout,
                    cleanStderr,
                    duration,
                    getRunnerName(),
                    "Executed in Wandbox Cloud Isolated Sandbox (OpenJDK 21 LTS, Linux Container, Zero Host Footprint)"
            );

        } catch (Exception e) {
            log.error("Wandbox execution failed", e);
            long duration = System.currentTimeMillis() - startTime;
            return new ExecutionResult("FAILED", 1, "", "Wandbox runner exception: " + e.getMessage(),
                    duration, getRunnerName(), "Wandbox Cloud Sandbox Exception");
        }
    }

    private String extractPackageName(String code) {
        for (String line : code.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("package ") && trimmed.endsWith(";")) {
                return trimmed.substring(8, trimmed.length() - 1).trim();
            }
        }
        return "";
    }
}
