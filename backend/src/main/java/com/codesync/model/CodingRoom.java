package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "coding_rooms")
public class CodingRoom {

    @Id
    private Long id;

    @Indexed(unique = true)
    @Field("room_code")
    private String roomCode;

    private String name;

    private String description;

    @DocumentReference
    @JsonIgnoreProperties("members")
    private Project project;

    @DocumentReference
    @Field("host_user")
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User hostUser;

    @Field("is_active")
    private Boolean isActive = true;

    @Field("max_members")
    private Integer maxMembers = 10;

    @Indexed(unique = true, sparse = true)
    @Field("invite_token")
    private String inviteToken;

    @Field("active_file")
    private String activeFile = "src/main/java/Main.java";

    @Transient
    @JsonIgnoreProperties("room")
    private List<RoomMember> members = new ArrayList<>();

    @Field("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Field("updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    public CodingRoom() {}

    public CodingRoom(String roomCode, String name, String description, Project project, User hostUser) {
        this.roomCode = roomCode;
        this.name = name;
        this.description = description;
        this.project = project;
        this.hostUser = hostUser;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }

    public User getHostUser() { return hostUser; }
    public void setHostUser(User hostUser) { this.hostUser = hostUser; }

    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    public Integer getMaxMembers() { return maxMembers; }
    public void setMaxMembers(Integer maxMembers) { this.maxMembers = maxMembers; }

    public String getInviteToken() { return inviteToken; }
    public void setInviteToken(String inviteToken) { this.inviteToken = inviteToken; }

    public String getActiveFile() { return activeFile; }
    public void setActiveFile(String activeFile) { this.activeFile = activeFile; }

    public List<RoomMember> getMembers() { return members; }
    public void setMembers(List<RoomMember> members) { this.members = members; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
