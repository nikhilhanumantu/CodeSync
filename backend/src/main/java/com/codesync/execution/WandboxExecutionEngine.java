package com.codesync.execution;

import com.codesync.execution.adapter.LanguageAdapter;
import com.codesync.execution.adapter.LanguageAdapterRegistry;
import com.codesync.execution.adapter.WandboxPayload;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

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

@Component
public class WandboxExecutionEngine implements JavaExecutionEngine {

    private static final Logger log = LoggerFactory.getLogger(WandboxExecutionEngine.class);

    @Value("${codesync.execution.wandbox.api-url:https://wandbox.org/api/compile.json}")
    private String apiUrl;

    private final ObjectMapper objectMapper;
    private final LanguageAdapterRegistry adapterRegistry;
    private final HttpClient httpClient;
    private final Map<Long, CompletableFuture<?>> activeFutures = new ConcurrentHashMap<>();

    private volatile boolean cachedAvailable = true;
    private volatile long lastHealthCheckTime = 0;
    private static final long HEALTH_CHECK_INTERVAL_MS = 60_000;

    public WandboxExecutionEngine(ObjectMapper objectMapper, LanguageAdapterRegistry adapterRegistry) {
        this.objectMapper = objectMapper;
        this.adapterRegistry = adapterRegistry;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public String getRunnerName() {
        return "WANDBOX";
    }

    @Override
    public boolean supportsLanguage(String languageId) {
        try {
            adapterRegistry.getRequiredAdapter(languageId);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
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
                    .timeout(Duration.ofSeconds(4))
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
                log.info("Wandbox execution job #{} aborted upon user request.", jobId);
            }
        }
    }

    @Override
    public ExecutionResult runProject(Long jobId, String workDir, String entryFile, String languageId,
                                      String standardInput, long timeoutSeconds, Consumer<Process> onProcessStart) {
        long startTime = System.currentTimeMillis();
        Path rootPath = Paths.get(workDir);

        if (!Files.exists(rootPath)) {
            return new ExecutionResult("FAILED", 1, "", "Execution working directory does not exist: " + workDir,
                    0, getRunnerName(), "Wandbox Sandbox Validation Error");
        }

        try {
            LanguageAdapter adapter = adapterRegistry.getRequiredAdapter(languageId);
            WandboxPayload wandboxPayload = adapter.prepareWandboxPayload(rootPath, entryFile);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("compiler", wandboxPayload.getCompiler());
            payload.put("code", wandboxPayload.getCode());
            if (!wandboxPayload.getCodes().isEmpty()) {
                payload.put("codes", wandboxPayload.getCodes());
            }
            if (wandboxPayload.getCompilerOptionRaw() != null && !wandboxPayload.getCompilerOptionRaw().isBlank()) {
                payload.put("compiler-option-raw", wandboxPayload.getCompilerOptionRaw());
            }
            if (wandboxPayload.getRuntimeOptionRaw() != null && !wandboxPayload.getRuntimeOptionRaw().isBlank()) {
                payload.put("runtime-option-raw", wandboxPayload.getRuntimeOptionRaw());
            }
            payload.put("save", false);
            if (standardInput != null && !standardInput.isEmpty()) {
                payload.put("stdin", standardInput);
            }

            String jsonBody = objectMapper.writeValueAsString(payload);

            int waitSecs = (int) Math.max(8, Math.min(Math.max(wandboxPayload.getWaitSeconds(), 8), Math.max(timeoutSeconds, 8)));
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(apiUrl))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(waitSecs + 4))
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

            String cleanStderr = wandboxPayload.getStderrSanitizer().apply(stderr.toString()).trim();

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

            String displayLang = adapter.getDefinition().getDisplayName();
            return new ExecutionResult(
                    finalStatus,
                    exitCode,
                    stdout,
                    cleanStderr,
                    duration,
                    getRunnerName(),
                    "Executed in Wandbox Cloud Isolated Sandbox (" + displayLang + ", Linux Container, Zero Host Footprint)"
            );

        } catch (Exception e) {
            log.error("Wandbox execution failed for language={}", languageId, e);
            long duration = System.currentTimeMillis() - startTime;
            return new ExecutionResult("FAILED", 1, "", "Wandbox runner exception: " + e.getMessage(),
                    duration, getRunnerName(), "Wandbox Cloud Sandbox Exception");
        }
    }
}
