package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "room_members", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"room_id", "user_id"})
})
public class RoomMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    @JsonIgnoreProperties("members")
    private CodingRoom room;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "user_id", nullable = false)
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.EDITOR;

    @Column(name = "is_online", nullable = false)
    private Boolean isOnline = true;

    @Column(name = "current_cursor_line")
    private Integer currentCursorLine = 1;

    @Column(name = "current_cursor_col")
    private Integer currentCursorCol = 1;

    @Column(name = "cursor_color", length = 20)
    private String cursorColor = "#7138F5";

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt = LocalDateTime.now();

    public RoomMember() {}

    public RoomMember(CodingRoom room, User user, Role role, String cursorColor) {
        this.room = room;
        this.user = user;
        this.role = role != null ? role : Role.EDITOR;
        this.cursorColor = cursorColor != null ? cursorColor : "#7138F5";
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public CodingRoom getRoom() { return room; }
    public void setRoom(CodingRoom room) { this.room = room; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public Boolean getIsOnline() { return isOnline; }
    public void setIsOnline(Boolean isOnline) { this.isOnline = isOnline; }

    public Integer getCurrentCursorLine() { return currentCursorLine; }
    public void setCurrentCursorLine(Integer currentCursorLine) { this.currentCursorLine = currentCursorLine; }

    public Integer getCurrentCursorCol() { return currentCursorCol; }
    public void setCurrentCursorCol(Integer currentCursorCol) { this.currentCursorCol = currentCursorCol; }

    public String getCursorColor() { return cursorColor; }
    public void setCursorColor(String cursorColor) { this.cursorColor = cursorColor; }

    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
