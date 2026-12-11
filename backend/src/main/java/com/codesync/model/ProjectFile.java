package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;

@Document(collection = "project_files")
@CompoundIndex(name = "project_path_idx", def = "{'project': 1, 'path': 1}", unique = true)
public class ProjectFile {

    @Id
    private Long id;

    @DocumentReference
    @JsonIgnoreProperties("members")
    private Project project;

    @DocumentReference
    private ProjectFile parent;

    private String name;

    private String path;

    @Field("is_directory")
    private Boolean isDirectory = false;

    private String content = "";

    private String language = "java";

    @Field("size_bytes")
    private Long sizeBytes = 0L;

    @Field("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Field("updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    public ProjectFile() {}

    public ProjectFile(Project project, String name, String path, Boolean isDirectory, String content, String language) {
        this.project = project;
        this.name = name;
        this.path = path;
        this.isDirectory = isDirectory != null ? isDirectory : false;
        this.content = content != null ? content : "";
        this.language = language != null ? language : "java";
        this.sizeBytes = content != null ? (long) content.length() : 0L;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }

    public ProjectFile getParent() { return parent; }
    public void setParent(ProjectFile parent) { this.parent = parent; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }

    public Boolean getIsDirectory() { return isDirectory; }
    public void setIsDirectory(Boolean isDirectory) { this.isDirectory = isDirectory; }

    public String getContent() { return content; }
    public void setContent(String content) {
        this.content = content;
        if (content != null) {
            this.sizeBytes = (long) content.length();
        }
    }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
