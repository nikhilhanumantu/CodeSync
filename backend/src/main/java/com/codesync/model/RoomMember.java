package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;

@Document(collection = "room_members")
@CompoundIndex(name = "room_user_idx", def = "{'room': 1, 'user': 1}", unique = true)
public class RoomMember {

    @Id
    private Long id;

    @DocumentReference
    @JsonIgnoreProperties("members")
    private CodingRoom room;

    @DocumentReference
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User user;

    private Role role = Role.EDITOR;

    @Field("is_online")
    private Boolean isOnline = true;

    @Field("current_cursor_line")
    private Integer currentCursorLine = 1;

    @Field("current_cursor_col")
    private Integer currentCursorCol = 1;

    @Field("cursor_color")
    private String cursorColor = "#7138F5";

    @Field("last_seen_at")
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
