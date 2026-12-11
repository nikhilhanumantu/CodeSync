package com.codesync.dto;

import com.codesync.model.Role;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.List;

public class ProjectDto {

    public static class CreateProjectRequest {
        @NotBlank(message = "Project name is required")
        private String name;
        private String description;
        private String visibility = "PRIVATE";
        private String template = "JAVA_STANDARD"; // JAVA_STANDARD, SPRING_BOOT, EMPTY
        private String language = "java";

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getVisibility() { return visibility; }
        public void setVisibility(String visibility) { this.visibility = visibility; }

        public String getTemplate() { return template; }
        public void setTemplate(String template) { this.template = template; }

        public String getLanguage() { return language; }
        public void setLanguage(String language) { this.language = language; }
    }

    public static class UpdateProjectRequest {
        private String name;
        private String description;
        private String visibility;
        private Boolean isArchived;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public String getVisibility() { return visibility; }
        public void setVisibility(String visibility) { this.visibility = visibility; }

        public Boolean getIsArchived() { return isArchived; }
        public void setIsArchived(Boolean isArchived) { this.isArchived = isArchived; }
    }

    public static class ProjectResponse {
        private Long id;
        private String name;
        private String description;
        private AuthDto.UserSummary owner;
        private String visibility;
        private Boolean isArchived;
        private String defaultBranch;
        private Integer memberCount;
        private Integer activeRoomCount;
        private String primaryLanguage;
        private List<AuthDto.UserSummary> activeCollaborators;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public AuthDto.UserSummary getOwner() { return owner; }
        public void setOwner(AuthDto.UserSummary owner) { this.owner = owner; }

        public String getVisibility() { return visibility; }
        public void setVisibility(String visibility) { this.visibility = visibility; }

        public Boolean getIsArchived() { return isArchived; }
        public void setIsArchived(Boolean isArchived) { this.isArchived = isArchived; }

        public String getDefaultBranch() { return defaultBranch; }
        public void setDefaultBranch(String defaultBranch) { this.defaultBranch = defaultBranch; }

        public Integer getMemberCount() { return memberCount; }
        public void setMemberCount(Integer memberCount) { this.memberCount = memberCount; }

        public Integer getActiveRoomCount() { return activeRoomCount; }
        public void setActiveRoomCount(Integer activeRoomCount) { this.activeRoomCount = activeRoomCount; }

        public String getPrimaryLanguage() { return primaryLanguage; }
        public void setPrimaryLanguage(String primaryLanguage) { this.primaryLanguage = primaryLanguage; }

        public List<AuthDto.UserSummary> getActiveCollaborators() { return activeCollaborators; }
        public void setActiveCollaborators(List<AuthDto.UserSummary> activeCollaborators) { this.activeCollaborators = activeCollaborators; }

        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class AddMemberRequest {
        @NotBlank(message = "Username or email is required")
        private String usernameOrEmail;
        private Role role = Role.EDITOR;

        public String getUsernameOrEmail() { return usernameOrEmail; }
        public void setUsernameOrEmail(String usernameOrEmail) { this.usernameOrEmail = usernameOrEmail; }

        public Role getRole() { return role; }
        public void setRole(Role role) { this.role = role; }
    }
}
