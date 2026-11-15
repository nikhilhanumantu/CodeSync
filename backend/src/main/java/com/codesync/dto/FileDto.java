package com.codesync.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.List;

public class FileDto {

    public static class CreateFileRequest {
        @NotBlank(message = "Path is required")
        private String path;
        private String name;
        private Boolean isDirectory = false;
        private String content = "";
        private String language = "java";

        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public Boolean getIsDirectory() { return isDirectory; }
        public void setIsDirectory(Boolean isDirectory) { this.isDirectory = isDirectory; }

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }

        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }
    }

    public static class UpdateFileRequest {
        private String content;

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }
    }

    public static class FileResponse {
        private Long id;
        private Long projectId;
        private String name;
        private String path;
        private Boolean isDirectory;
        private String content;
        private String language;
        private Long sizeBytes;
        private LocalDateTime updatedAt;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public Long getProjectId() { return projectId; }
        public void setProjectId(Long projectId) { this.projectId = projectId; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }

        public Boolean getIsDirectory() { return isDirectory; }
        public void setIsDirectory(Boolean isDirectory) { this.isDirectory = isDirectory; }

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }

        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }

        public Long getSizeBytes() { return sizeBytes; }
        public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }

        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class FileNode {
        private String name;
        private String path;
        private Boolean isDirectory;
        private String language;
        private List<FileNode> children;

        public FileNode() {}

        public FileNode(String name, String path, Boolean isDirectory, String language, List<FileNode> children) {
            this.name = name;
            this.path = path;
            this.isDirectory = isDirectory;
            this.language = language;
            this.children = children;
        }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getPath() { return path; }
        public void setPath(String path) { this.path = path; }

        public Boolean getIsDirectory() { return isDirectory; }
        public void setIsDirectory(Boolean isDirectory) { this.isDirectory = isDirectory; }

        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }

        public List<FileNode> getChildren() { return children; }
        public void setChildren(List<FileNode> children) { this.children = children; }
    }
}
