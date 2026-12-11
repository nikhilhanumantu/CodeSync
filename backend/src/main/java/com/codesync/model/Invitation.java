package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;

@Document(collection = "invitations")
public class Invitation {

    @Id
    private Long id;

    @Indexed(unique = true)
    private String token;

    @DocumentReference
    @JsonIgnoreProperties("members")
    private Project project;

    @DocumentReference
    @JsonIgnoreProperties("members")
    private CodingRoom room;

    @DocumentReference
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User inviter;

    @Field("invitee_email")
    private String inviteeEmail;

    private Role role = Role.EDITOR;

    private String status = "PENDING"; // PENDING, ACCEPTED, EXPIRED, REVOKED

    @Field("expires_at")
    private LocalDateTime expiresAt;

    @Field("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public Invitation() {}

    public Invitation(String token, Project project, CodingRoom room, User inviter, String inviteeEmail, Role role, LocalDateTime expiresAt) {
        this.token = token;
        this.project = project;
        this.room = room;
        this.inviter = inviter;
        this.inviteeEmail = inviteeEmail;
        this.role = role != null ? role : Role.EDITOR;
        this.expiresAt = expiresAt != null ? expiresAt : LocalDateTime.now().plusDays(7);
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }

    public Project getProject() { return project; }
    public void setProject(Project project) { this.project = project; }

    public CodingRoom getRoom() { return room; }
    public void setRoom(CodingRoom room) { this.room = room; }

    public User getInviter() { return inviter; }
    public void setInviter(User inviter) { this.inviter = inviter; }

    public String getInviteeEmail() { return inviteeEmail; }
    public void setInviteeEmail(String inviteeEmail) { this.inviteeEmail = inviteeEmail; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
