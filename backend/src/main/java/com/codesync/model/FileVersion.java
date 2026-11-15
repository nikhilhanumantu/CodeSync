package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "file_versions")
public class FileVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "file_id", nullable = false)
    @JsonIgnore
    private ProjectFile file;

    @JsonProperty("fileId")
    public Long getFileId() {
        return file != null ? file.getId() : null;
    }

    @Column(name = "version_number", nullable = false)
    private Integer versionNumber;

    @Column(name = "commit_message", nullable = false, length = 255)
    private String commitMessage;

    @Column(name = "content_snapshot", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String contentSnapshot;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "author_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User author;

    @Column(name = "lines_added")
    private Integer linesAdded = 0;

    @Column(name = "lines_deleted")
    private Integer linesDeleted = 0;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public FileVersion() {}

    public FileVersion(ProjectFile file, Integer versionNumber, String commitMessage, String contentSnapshot, User author, Integer linesAdded, Integer linesDeleted) {
        this.file = file;
        this.versionNumber = versionNumber;
        this.commitMessage = commitMessage;
        this.contentSnapshot = contentSnapshot;
        this.author = author;
        this.linesAdded = linesAdded != null ? linesAdded : 0;
        this.linesDeleted = linesDeleted != null ? linesDeleted : 0;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public ProjectFile getFile() { return file; }
    public void setFile(ProjectFile file) { this.file = file; }

    public Integer getVersionNumber() { return versionNumber; }
    public void setVersionNumber(Integer versionNumber) { this.versionNumber = versionNumber; }

    public String getCommitMessage() { return commitMessage; }
    public void setCommitMessage(String commitMessage) { this.commitMessage = commitMessage; }

    public String getContentSnapshot() { return contentSnapshot; }
    public void setContentSnapshot(String contentSnapshot) { this.contentSnapshot = contentSnapshot; }

    public User getAuthor() { return author; }
    public void setAuthor(User author) { this.author = author; }

    public Integer getLinesAdded() { return linesAdded; }
    public void setLinesAdded(Integer linesAdded) { this.linesAdded = linesAdded; }

    public Integer getLinesDeleted() { return linesDeleted; }
    public void setLinesDeleted(Integer linesDeleted) { this.linesDeleted = linesDeleted; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
