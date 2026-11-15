package com.codesync.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.List;

public class VersionDto {

    public static class CreateSnapshotRequest {
        private Long fileId;
        @NotBlank(message = "Commit message is required")
        private String commitMessage;
        private String content; // Optional current content to commit

        public Long getFileId() { return fileId; }
        public void setFileId(Long fileId) { this.fileId = fileId; }

        public String getCommitMessage() { return commitMessage; }
        public void setCommitMessage(String commitMessage) { this.commitMessage = commitMessage; }

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }

    public static class VersionResponse {
        private Long id;
        private Long fileId;
        private Integer versionNumber;
        private String commitMessage;
        private String contentSnapshot;
        private AuthDto.UserSummary author;
        private Integer linesAdded;
        private Integer linesDeleted;
        private LocalDateTime createdAt;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public Long getFileId() { return fileId; }
        public void setFileId(Long fileId) { this.fileId = fileId; }

        public Integer getVersionNumber() { return versionNumber; }
        public void setVersionNumber(Integer versionNumber) { this.versionNumber = versionNumber; }

        public String getCommitMessage() { return commitMessage; }
        public void setCommitMessage(String commitMessage) { this.commitMessage = commitMessage; }

        public String getContentSnapshot() { return contentSnapshot; }
        public void setContentSnapshot(String contentSnapshot) { this.contentSnapshot = contentSnapshot; }

        public AuthDto.UserSummary getAuthor() { return author; }
        public void setAuthor(AuthDto.UserSummary author) { this.author = author; }

        public Integer getLinesAdded() { return linesAdded; }
        public void setLinesAdded(Integer linesAdded) { this.linesAdded = linesAdded; }

        public Integer getLinesDeleted() { return linesDeleted; }
        public void setLinesDeleted(Integer linesDeleted) { this.linesDeleted = linesDeleted; }

        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    }

    public static class VersionDiffResponse {
        private Integer fromVersion;
        private Integer toVersion;
        private List<DiffLine> diffLines;
        private Integer totalAdded;
        private Integer totalDeleted;

        public VersionDiffResponse() {}

        public VersionDiffResponse(Integer fromVersion, Integer toVersion, List<DiffLine> diffLines, Integer totalAdded, Integer totalDeleted) {
            this.fromVersion = fromVersion;
            this.toVersion = toVersion;
            this.diffLines = diffLines;
            this.totalAdded = totalAdded;
            this.totalDeleted = totalDeleted;
        }

        public Integer getFromVersion() { return fromVersion; }
        public void setFromVersion(Integer fromVersion) { this.fromVersion = fromVersion; }

        public Integer getToVersion() { return toVersion; }
        public void setToVersion(Integer toVersion) { this.toVersion = toVersion; }

        public List<DiffLine> getDiffLines() { return diffLines; }
        public void setDiffLines(List<DiffLine> diffLines) { this.diffLines = diffLines; }

        public Integer getTotalAdded() { return totalAdded; }
        public void setTotalAdded(Integer totalAdded) { this.totalAdded = totalAdded; }

        public Integer getTotalDeleted() { return totalDeleted; }
        public void setTotalDeleted(Integer totalDeleted) { this.totalDeleted = totalDeleted; }
    }

    public static class DiffLine {
        private String type; // ADDED, DELETED, UNCHANGED
        private Integer oldLineNumber;
        private Integer newLineNumber;
        private String text;

        public DiffLine() {}

        public DiffLine(String type, Integer oldLineNumber, Integer newLineNumber, String text) {
            this.type = type;
            this.oldLineNumber = oldLineNumber;
            this.newLineNumber = newLineNumber;
            this.text = text;
        }

        public String getType() { return type; }
        public void setType(String type) { this.type = type; }

        public Integer getOldLineNumber() { return oldLineNumber; }
        public void setOldLineNumber(Integer oldLineNumber) { this.oldLineNumber = oldLineNumber; }

        public Integer getNewLineNumber() { return newLineNumber; }
        public void setNewLineNumber(Integer newLineNumber) { this.newLineNumber = newLineNumber; }

        public String getText() { return text; }
        public void setText(String text) { this.text = text; }
    }
}
