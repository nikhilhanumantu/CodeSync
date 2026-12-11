package com.codesync.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;

public class ExecutionDto {

    public static class RunCodeRequest {
        private Long projectId;
        @NotBlank(message = "Entry file is required")
        private String entryFile = "src/main/java/Main.java";
        private String language; // optional: auto-detected from entryFile if omitted
        private String sourceCode; // optional override for current active editor buffer
        private String standardInput; // optional stdin
        private java.util.Map<String, String> projectFiles; // all active editor buffers

        public Long getProjectId() { return projectId; }
        public void setProjectId(Long projectId) { this.projectId = projectId; }

        public String getEntryFile() { return entryFile; }
        public void setEntryFile(String entryFile) { this.entryFile = entryFile; }

        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }

        public String getSourceCode() { return sourceCode; }
        public void setSourceCode(String sourceCode) { this.sourceCode = sourceCode; }

        public String getStandardInput() { return standardInput; }
        public void setStandardInput(String standardInput) { this.standardInput = standardInput; }

        public java.util.Map<String, String> getProjectFiles() { return projectFiles; }
        public void setProjectFiles(java.util.Map<String, String> projectFiles) { this.projectFiles = projectFiles; }
    }

    public static class ExecutionResultResponse {
        private Long jobId;
        private String status; // COMPLETED, FAILED, TIMED_OUT, CANCELLED
        private Integer exitCode;
        private String stdout;
        private String stderr;
        private Long executionDurationMs;
        private String runnerType; // DOCKER or LOCAL_SANDBOX
        private String language;
        private String securityNotice;
        private LocalDateTime completedAt;

        public ExecutionResultResponse() {}

        public ExecutionResultResponse(Long jobId, String status, Integer exitCode, String stdout, String stderr, Long executionDurationMs, String runnerType, String securityNotice) {
            this.jobId = jobId;
            this.status = status;
            this.exitCode = exitCode;
            this.stdout = stdout;
            this.stderr = stderr;
            this.executionDurationMs = executionDurationMs;
            this.runnerType = runnerType;
            this.securityNotice = securityNotice;
            this.completedAt = LocalDateTime.now();
        }

        public Long getJobId() { return jobId; }
        public void setJobId(Long jobId) { this.jobId = jobId; }

        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }

        public Integer getExitCode() { return exitCode; }
        public void setExitCode(Integer exitCode) { this.exitCode = exitCode; }

        public String getStdout() { return stdout; }
        public void setStdout(String stdout) { this.stdout = stdout; }

        public String getStderr() { return stderr; }
        public void setStderr(String stderr) { this.stderr = stderr; }

        public Long getExecutionDurationMs() { return executionDurationMs; }
        public void setExecutionDurationMs(Long executionDurationMs) { this.executionDurationMs = executionDurationMs; }

        public String getRunnerType() { return runnerType; }
        public void setRunnerType(String runnerType) { this.runnerType = runnerType; }

        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }

        public String getSecurityNotice() { return securityNotice; }
        public void setSecurityNotice(String securityNotice) { this.securityNotice = securityNotice; }

        public LocalDateTime getCompletedAt() { return completedAt; }
        public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    }
}
