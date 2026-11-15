package com.codesync.execution;

public class ExecutionResult {
    private final String status; // COMPLETED, FAILED, TIMED_OUT, CANCELLED
    private final int exitCode;
    private final String stdout;
    private final String stderr;
    private final long durationMs;
    private final String runnerType;
    private final String securityNotice;

    public ExecutionResult(String status, int exitCode, String stdout, String stderr, long durationMs, String runnerType, String securityNotice) {
        this.status = status;
        this.exitCode = exitCode;
        this.stdout = stdout;
        this.stderr = stderr;
        this.durationMs = durationMs;
        this.runnerType = runnerType;
        this.securityNotice = securityNotice;
    }

    public String getStatus() { return status; }
    public int getExitCode() { return exitCode; }
    public String getStdout() { return stdout; }
    public String getStderr() { return stderr; }
    public long getDurationMs() { return durationMs; }
    public String getRunnerType() { return runnerType; }
    public String getSecurityNotice() { return securityNotice; }
}
