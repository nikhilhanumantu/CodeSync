package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "execution_jobs")
public class ExecutionJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    @JsonIgnoreProperties({"hibernateLazyInitializer", "handler", "members", "files"})
    private Project project;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User user;

    @Column(name = "entry_file", nullable = false, length = 255)
    private String entryFile = "src/main/java/Main.java";

    @Column(nullable = false, length = 20)
    private String status = "QUEUED"; // QUEUED, RUNNING, COMPLETED, FAILED, TIMED_OUT, CANCELLED

    @Column(name = "exit_code")
    private Integer exitCode;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String stdout;

    @Column(columnDefinition = "MEDIUMTEXT")
    private String stderr;

    @Column(name = "execution_duration_ms")
    private Long executionDurationMs;

    @Column(name = "runner_type", length = 30)
    private String runnerType = "LOCAL_SANDBOX"; // DOCKER, LOCAL_SANDBOX

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public ExecutionJob() {}

    public ExecutionJob(Project project, User user, String entryFile, String runnerType) {
        this.project = project;
        this.user = user;
        this.entryFile = entryFile != null ? entryFile : "src/main/java/Main.java";
        this.runnerType = runnerType != null ? runnerType : "LOCAL_SANDBOX";
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }

    @com.fasterxml.jackson.annotation.JsonProperty("projectId")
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
