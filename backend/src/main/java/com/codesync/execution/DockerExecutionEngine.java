package com.codesync.execution;

import com.codesync.execution.adapter.LanguageAdapter;
import com.codesync.execution.adapter.LanguageAdapterRegistry;
import com.codesync.execution.adapter.SandboxCommandSpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Component
public class DockerExecutionEngine implements JavaExecutionEngine {

    private static final Logger log = LoggerFactory.getLogger(DockerExecutionEngine.class);
    private final LanguageAdapterRegistry adapterRegistry;

    public DockerExecutionEngine(LanguageAdapterRegistry adapterRegistry) {
        this.adapterRegistry = adapterRegistry;
    }

    @Override
    public String getRunnerName() {
        return "DOCKER";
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
        try {
            Process process = new ProcessBuilder("docker", "info").start();
            return process.waitFor(2, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ExecutionResult runProject(Long jobId, String workDir, String entryFile, String languageId,
                                      String standardInput, long timeoutSeconds, Consumer<Process> onProcessStart) {
        long startTime = System.currentTimeMillis();
        Path rootPath = Paths.get(workDir).toAbsolutePath();
        String containerName = jobId != null ? "codesync-job-" + jobId : "codesync-run-" + System.currentTimeMillis();

        try {
            LanguageAdapter adapter = adapterRegistry.getRequiredAdapter(languageId);
            SandboxCommandSpec spec = adapter.buildDockerCommand(rootPath, entryFile);

            List<String> dockerCmd = new ArrayList<>();
            dockerCmd.add("docker");
            dockerCmd.add("run");
            dockerCmd.add("--rm");
            dockerCmd.add("--name");
            dockerCmd.add(containerName);
            if (standardInput != null && !standardInput.isEmpty()) {
                dockerCmd.add("-i");
            }
            dockerCmd.add("--network");
            dockerCmd.add("none");
            dockerCmd.add("--memory");
            dockerCmd.add("256m");
            dockerCmd.add("--cpus");
            dockerCmd.add("1.0");
            dockerCmd.add("--pids-limit");
            dockerCmd.add("64");
            dockerCmd.add("-v");
            dockerCmd.add(rootPath.toString().replace("\\", "/") + ":/workspace:rw");
            dockerCmd.add("-w");
            dockerCmd.add("/workspace");
            dockerCmd.add(spec.getDockerImage());
            dockerCmd.add("sh");
            dockerCmd.add("-c");
            dockerCmd.add(spec.getDockerShellCommand());
            dockerCmd.add("sh");
            dockerCmd.add(spec.getDockerArg());

            ProcessBuilder pb = new ProcessBuilder(dockerCmd);
            Process process = pb.start();

            if (onProcessStart != null) {
                onProcessStart.accept(process);
            }

            if (standardInput != null && !standardInput.isEmpty()) {
                try (OutputStream os = process.getOutputStream()) {
                    os.write(standardInput.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } catch (IOException ignored) {}
            }

            CompletableFuture<String> stdoutFuture = JavaSourceUtils.readStreamAsync(process.getInputStream());
            CompletableFuture<String> stderrFuture = JavaSourceUtils.readStreamAsync(process.getErrorStream());

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            long duration = System.currentTimeMillis() - startTime;

            if (!finished) {
                process.destroyForcibly();
                try {
                    new ProcessBuilder("docker", "kill", containerName).start().waitFor(2, TimeUnit.SECONDS);
                } catch (Exception ignored) {}
                process.waitFor(2, TimeUnit.SECONDS);

                String stdout = JavaSourceUtils.collectStream(stdoutFuture);
                String stderr = JavaSourceUtils.collectStream(stderrFuture);
                return new ExecutionResult("TIMED_OUT", -1, stdout,
                        "Docker container execution timed out after " + timeoutSeconds + " seconds.\n" + stderr,
                        duration, getRunnerName(), "Docker Isolated Sandbox (Network Disabled, 256MB RAM Limit)");
            }

            String stdout = JavaSourceUtils.collectStream(stdoutFuture);
            String stderr = JavaSourceUtils.collectStream(stderrFuture);

            int exitCode = process.exitValue();
            String status = exitCode == 0 ? "COMPLETED" : "FAILED";

            return new ExecutionResult(
                    status,
                    exitCode,
                    stdout,
                    stderr,
                    duration,
                    getRunnerName(),
                    "Executed in Docker Container (" + adapter.getDefinition().getDisplayName() + ", Network: NONE, RAM: 256MB, CPUs: 1.0)"
            );

        } catch (Exception e) {
            log.error("Docker execution failed", e);
            try {
                new ProcessBuilder("docker", "rm", "-f", containerName).start();
            } catch (Exception ignored) {}

            return new ExecutionResult("FAILED", 1, "", "Docker runner exception: " + e.getMessage(),
                    System.currentTimeMillis() - startTime, getRunnerName(), "Docker Execution Exception");
        }
    }
}
