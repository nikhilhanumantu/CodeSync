package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;

@Document(collection = "execution_jobs")
public class ExecutionJob {

    @Id
    private Long id;

    @DocumentReference
    @JsonIgnore
    private Project project;

    @DocumentReference
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User user;

    @Field("entry_file")
    private String entryFile = "src/main/java/Main.java";

    private String status = "QUEUED"; // QUEUED, RUNNING, COMPLETED, FAILED, TIMED_OUT, CANCELLED

    @Field("exit_code")
    private Integer exitCode;

    private String stdout;

    private String stderr;

    @Field("execution_duration_ms")
    private Long executionDurationMs;

    @Field("runner_type")
    private String runnerType = "LOCAL_SANDBOX"; // WANDBOX, DOCKER, LOCAL_SANDBOX

    @Field("started_at")
    private LocalDateTime startedAt;

    @Field("completed_at")
    private LocalDateTime completedAt;

    @Field("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public ExecutionJob() {}

    public ExecutionJob(Project project, User user, String entryFile, String runnerType) {
        this.project = project;
        this.user = user;
        this.entryFile = entryFile != null ? entryFile : "src/main/java/Main.java";
        this.runnerType = runnerType != null ? runnerType : "LOCAL_SANDBOX";
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    @JsonIgnore
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }

    @JsonProperty("projectId")
    public Long getProjectId() { return project != null ? project.getId() : null; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getEntryFile() { return entryFile; }
    public void setEntryFile(String entryFile) { this.entryFile = entryFile; }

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

    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
