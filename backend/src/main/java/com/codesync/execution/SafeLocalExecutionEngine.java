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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

@Component
public class SafeLocalExecutionEngine implements JavaExecutionEngine {

    private static final Logger log = LoggerFactory.getLogger(SafeLocalExecutionEngine.class);
    private final LanguageAdapterRegistry adapterRegistry;

    public SafeLocalExecutionEngine(LanguageAdapterRegistry adapterRegistry) {
        this.adapterRegistry = adapterRegistry;
    }

    @Override
    public String getRunnerName() {
        return "LOCAL_SANDBOX";
    }

    @Override
    public boolean supportsLanguage(String languageId) {
        try {
            return adapterRegistry.getRequiredAdapter(languageId).isLocallySupported();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        try {
            return adapterRegistry.getRequiredAdapter("java").isLocallySupported();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public ExecutionResult runProject(Long jobId, String workDir, String entryFile, String languageId,
                                      String standardInput, long timeoutSeconds, Consumer<Process> onProcessStart) {
        long startTime = System.currentTimeMillis();
        Path rootPath = Paths.get(workDir);

        if (!Files.exists(rootPath)) {
            return new ExecutionResult("FAILED", 1, "", "Working directory does not exist: " + workDir,
                    0, getRunnerName(), "Sandbox validation error");
        }

        try {
            LanguageAdapter adapter = adapterRegistry.getRequiredAdapter(languageId);
            if (!adapter.isLocallySupported()) {
                return new ExecutionResult("FAILED", 1, "",
                        "Local compiler/runtime for " + adapter.getDefinition().getDisplayName() + " is not installed on host.",
                        System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox");
            }

            SandboxCommandSpec spec = adapter.buildLocalCommand(rootPath, entryFile);

            // 1. Optional compile step
            if (spec.hasCompileStep()) {
                ProcessBuilder compilePb = new ProcessBuilder(spec.getCompileCommand());
                compilePb.directory(rootPath.toFile());
                applySafeEnv(compilePb, spec);
                Process compileProcess = compilePb.start();

                if (onProcessStart != null) {
                    onProcessStart.accept(compileProcess);
                }

                CompletableFuture<String> compileOutFuture = JavaSourceUtils.readStreamAsync(compileProcess.getInputStream());
                CompletableFuture<String> compileErrFuture = JavaSourceUtils.readStreamAsync(compileProcess.getErrorStream());
                boolean compiled = compileProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS);

                if (!compiled) {
                    compileProcess.destroyForcibly();
                    compileProcess.waitFor(1, TimeUnit.SECONDS);
                    JavaSourceUtils.collectStream(compileOutFuture);
                    JavaSourceUtils.collectStream(compileErrFuture);
                    return new ExecutionResult("TIMED_OUT", -1, "",
                            "Compilation timed out after " + timeoutSeconds + " seconds.",
                            System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox (Process Terminated)");
                }

                JavaSourceUtils.collectStream(compileOutFuture);
                String compileErrors = JavaSourceUtils.collectStream(compileErrFuture);

                if (compileProcess.exitValue() != 0) {
                    return new ExecutionResult("FAILED", compileProcess.exitValue(), "", compileErrors,
                            System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox (Compilation Error)");
                }
            }

            // 2. Run step strictly outside Spring Boot JVM
            ProcessBuilder runPb = new ProcessBuilder(spec.getRunCommand());
            runPb.directory(rootPath.toFile());
            applySafeEnv(runPb, spec);

            Process runProcess = runPb.start();
            if (onProcessStart != null) {
                onProcessStart.accept(runProcess);
            }

            if (standardInput != null && !standardInput.isEmpty()) {
                try (OutputStream os = runProcess.getOutputStream()) {
                    os.write(standardInput.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } catch (IOException ignored) {}
            }

            CompletableFuture<String> stdoutFuture = JavaSourceUtils.readStreamAsync(runProcess.getInputStream());
            CompletableFuture<String> stderrFuture = JavaSourceUtils.readStreamAsync(runProcess.getErrorStream());

            boolean finished = runProcess.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            long duration = System.currentTimeMillis() - startTime;

            if (!finished) {
                runProcess.destroyForcibly();
                runProcess.waitFor(2, TimeUnit.SECONDS);
                String stdout = JavaSourceUtils.collectStream(stdoutFuture);
                String stderr = JavaSourceUtils.collectStream(stderrFuture);
                return new ExecutionResult("TIMED_OUT", -1, stdout,
                        "Execution timed out after " + timeoutSeconds + " seconds.\n" + stderr,
                        duration, getRunnerName(), "Execution Timeout Enforced (Safe Local Sandbox)");
            }

            String stdout = JavaSourceUtils.collectStream(stdoutFuture);
            String stderr = JavaSourceUtils.collectStream(stderrFuture);

            int exitCode = runProcess.exitValue();
            String status = exitCode == 0 ? "COMPLETED" : "FAILED";

            return new ExecutionResult(
                    status,
                    exitCode,
                    stdout,
                    stderr,
                    duration,
                    getRunnerName(),
                    "Executed in Process-Isolated Sandbox (" + adapter.getDefinition().getDisplayName() + ", Non-JVM Child Process, Timeout: " + timeoutSeconds + "s)"
            );

        } catch (Exception e) {
            log.error("Execution error in SafeLocalExecutionEngine", e);
            return new ExecutionResult("FAILED", 1, "", "Runtime runner exception: " + e.getMessage(),
                    System.currentTimeMillis() - startTime, getRunnerName(), "Safe Local Sandbox Exception");
        }
    }

    private void applySafeEnv(ProcessBuilder pb, SandboxCommandSpec spec) {
        pb.environment().clear();
        for (String varName : new String[]{"PATH", "JAVA_HOME", "SystemRoot", "WINDIR", "TEMP", "TMP", "USERPROFILE", "SystemDrive", "LOCALAPPDATA", "APPDATA"}) {
            String val = System.getenv(varName);
            if (val != null) {
                pb.environment().put(varName, val);
            }
        }
        if (spec.getExtraEnv() != null && !spec.getExtraEnv().isEmpty()) {
            pb.environment().putAll(spec.getExtraEnv());
        }
    }
}
