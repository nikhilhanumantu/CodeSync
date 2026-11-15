package com.codesync.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDateTime;
import java.util.List;

public class RoomDto {

    public static class CreateRoomRequest {
        @NotBlank(message = "Room name is required")
        private String name;
        private String description;
        private Long projectId;
        private Integer maxMembers = 10;
        private String activeFile = "src/main/java/Main.java";

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public Long getProjectId() { return projectId; }
        public void setProjectId(Long projectId) { this.projectId = projectId; }

        public Integer getMaxMembers() { return maxMembers; }
        public void setMaxMembers(Integer maxMembers) { this.maxMembers = maxMembers; }

        public String getActiveFile() { return activeFile; }
        public void setActiveFile(String activeFile) { this.activeFile = activeFile; }
    }

    public static class RoomResponse {
        private Long id;
        private String roomCode;
        private String name;
        private String description;
        private Long projectId;
        private String projectName;
        private AuthDto.UserSummary hostUser;
        private Boolean isActive;
        private Integer maxMembers;
        private Integer onlineMembersCount;
        private String inviteToken;
        private String activeFile;
        private List<RoomMemberDto> members;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public String getRoomCode() { return roomCode; }
        public void setRoomCode(String roomCode) { this.roomCode = roomCode; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }

        public Long getProjectId() { return projectId; }
        public void setProjectId(Long projectId) { this.projectId = projectId; }

        public String getProjectName() { return projectName; }
        public void setProjectName(String projectName) { this.projectName = projectName; }

        public AuthDto.UserSummary getHostUser() { return hostUser; }
        public void setHostUser(AuthDto.UserSummary hostUser) { this.hostUser = hostUser; }

        public Boolean getIsActive() { return isActive; }
        public void setIsActive(Boolean isActive) { this.isActive = isActive; }

        public Integer getMaxMembers() { return maxMembers; }
        public void setMaxMembers(Integer maxMembers) { this.maxMembers = maxMembers; }

        public Integer getOnlineMembersCount() { return onlineMembersCount; }
        public void setOnlineMembersCount(Integer onlineMembersCount) { this.onlineMembersCount = onlineMembersCount; }

        public String getInviteToken() { return inviteToken; }
        public void setInviteToken(String inviteToken) { this.inviteToken = inviteToken; }

        public String getActiveFile() { return activeFile; }
        public void setActiveFile(String activeFile) { this.activeFile = activeFile; }

        public List<RoomMemberDto> getMembers() { return members; }
        public void setMembers(List<RoomMemberDto> members) { this.members = members; }

        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

        public LocalDateTime getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    }

    public static class RoomMemberDto {
        private Long userId;
        private String username;
        private String fullName;
        private String avatarUrl;
        private String role;
        private Boolean isOnline;
        private String cursorColor;
        private Integer cursorLine;
        private Integer cursorCol;

        public Long getUserId() { return userId; }
        public void setUserId(Long userId) { this.userId = userId; }

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }

        public String getFullName() { return fullName; }
        public void setFullName(String fullName) { this.fullName = fullName; }

        public String getAvatarUrl() { return avatarUrl; }
        public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }

        public Boolean getIsOnline() { return isOnline; }
        public void setIsOnline(Boolean isOnline) { this.isOnline = isOnline; }

        public String getCursorColor() { return cursorColor; }
        public void setCursorColor(String cursorColor) { this.cursorColor = cursorColor; }

        public Integer getCursorLine() { return cursorLine; }
        public void setCursorLine(Integer cursorLine) { this.cursorLine = cursorLine; }

        public Integer getCursorCol() { return cursorCol; }
        public void setCursorCol(Integer cursorCol) { this.cursorCol = cursorCol; }
    }
}
