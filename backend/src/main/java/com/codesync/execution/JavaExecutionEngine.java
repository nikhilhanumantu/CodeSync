package com.codesync.execution;

import java.util.function.Consumer;

public interface JavaExecutionEngine {
    ExecutionResult runProject(Long jobId, String workDir, String entryFile, String languageId,
                               String standardInput, long timeoutSeconds, Consumer<Process> onProcessStart);

    default ExecutionResult runJavaProject(Long jobId, String workDir, String entryFile,
                                           String standardInput, long timeoutSeconds, Consumer<Process> onProcessStart) {
        return runProject(jobId, workDir, entryFile, "java", standardInput, timeoutSeconds, onProcessStart);
    }

    default ExecutionResult runJavaProject(String workDir, String entryFile, String standardInput, long timeoutSeconds) {
        return runProject(null, workDir, entryFile, "java", standardInput, timeoutSeconds, null);
    }

    default boolean supportsLanguage(String languageId) {
        return "java".equals(languageId);
    }

    String getRunnerName();
    boolean isAvailable();
}
