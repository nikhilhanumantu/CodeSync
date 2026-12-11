package com.codesync.websocket;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CollaborationMessage {
    private String type; // JOIN_ROOM, LEAVE_ROOM, SYNC_REQUEST, SYNC_UPDATE, CURSOR_UPDATE, SELECTION_UPDATE, USER_JOINED, USER_LEFT, CHAT_MESSAGE, SAVE_ACK, ACTIVE_FILE_CHANGE
    private String roomCode;
    private String clientId;
    private String senderUsername;
    private Long senderUserId;
    private String senderAvatar;
    private String senderColor;
    private String filePath;
    private String payload; // Code diff, incremental update, or chat body
    private String yjsUpdate; // Base64 encoded binary Yjs update
    private Boolean isYjs = false;
    private Integer cursorLine;
    private Integer cursorCol;
    private Long timestamp = System.currentTimeMillis();

    public CollaborationMessage() {}

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getRoomCode() { return roomCode; }
    public void setRoomCode(String roomCode) { this.roomCode = roomCode; }

    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }

    public String getSenderUsername() { return senderUsername; }
    public void setSenderUsername(String senderUsername) { this.senderUsername = senderUsername; }

    public Long getSenderUserId() { return senderUserId; }
    public void setSenderUserId(Long senderUserId) { this.senderUserId = senderUserId; }

    public String getSenderAvatar() { return senderAvatar; }
    public void setSenderAvatar(String senderAvatar) { this.senderAvatar = senderAvatar; }

    public String getSenderColor() { return senderColor; }
    public void setSenderColor(String senderColor) { this.senderColor = senderColor; }

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public String getYjsUpdate() { return yjsUpdate; }
    public void setYjsUpdate(String yjsUpdate) { this.yjsUpdate = yjsUpdate; }

    public Boolean getIsYjs() { return isYjs; }
    public void setIsYjs(Boolean isYjs) { this.isYjs = isYjs; }

    public Integer getCursorLine() { return cursorLine; }
    public void setCursorLine(Integer cursorLine) { this.cursorLine = cursorLine; }

    public Integer getCursorCol() { return cursorCol; }
    public void setCursorCol(Integer cursorCol) { this.cursorCol = cursorCol; }

    public Long getTimestamp() { return timestamp; }
    public void setTimestamp(Long timestamp) { this.timestamp = timestamp; }
}
