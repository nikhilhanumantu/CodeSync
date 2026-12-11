package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;

@Document(collection = "file_versions")
@CompoundIndex(name = "file_version_idx", def = "{'file': 1, 'versionNumber': 1}", unique = true)
public class FileVersion {

    @Id
    private Long id;

    @DocumentReference
    @JsonIgnore
    private ProjectFile file;

    @JsonProperty("fileId")
    public Long getFileId() {
        return file != null ? file.getId() : null;
    }

    @Field("version_number")
    private Integer versionNumber;

    @Field("commit_message")
    private String commitMessage;

    @Field("content_snapshot")
    private String contentSnapshot;

    @DocumentReference
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User author;

    @Field("lines_added")
    private Integer linesAdded = 0;

    @Field("lines_deleted")
    private Integer linesDeleted = 0;

    @Field("created_at")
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
