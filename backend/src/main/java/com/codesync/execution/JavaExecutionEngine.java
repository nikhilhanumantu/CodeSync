package com.codesync.execution;

import java.util.function.Consumer;

public interface JavaExecutionEngine {
    ExecutionResult runJavaProject(Long jobId, String workDir, String entryFile, String standardInput, long timeoutSeconds, Consumer<Process> onProcessStart);

    default ExecutionResult runJavaProject(String workDir, String entryFile, String standardInput, long timeoutSeconds) {
        return runJavaProject(null, workDir, entryFile, standardInput, timeoutSeconds, null);
    }

    String getRunnerName();
    boolean isAvailable();
}
