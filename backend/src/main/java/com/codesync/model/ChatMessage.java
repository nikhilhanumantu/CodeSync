package com.codesync.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.DocumentReference;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;

@Document(collection = "chat_messages")
public class ChatMessage {

    @Id
    private Long id;

    @DocumentReference
    @JsonIgnore
    private CodingRoom room;

    @JsonProperty("roomCode")
    public String getRoomCode() {
        return room != null ? room.getRoomCode() : null;
    }

    @DocumentReference
    @JsonIgnoreProperties({"passwordHash", "bio", "isActive"})
    private User user;

    private String message;

    @Field("message_type")
    private String messageType = "TEXT"; // TEXT, CODE, SYSTEM

    @Field("code_snippet")
    private String codeSnippet;

    @Field("code_language")
    private String codeLanguage = "java";

    @Field("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public ChatMessage() {}

    public ChatMessage(CodingRoom room, User user, String message, String messageType, String codeSnippet) {
        this.room = room;
        this.user = user;
        this.message = message;
        this.messageType = messageType != null ? messageType : "TEXT";
        this.codeSnippet = codeSnippet;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public CodingRoom getRoom() { return room; }
    public void setRoom(CodingRoom room) { this.room = room; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }

    public String getCodeSnippet() { return codeSnippet; }
    public void setCodeSnippet(String codeSnippet) { this.codeSnippet = codeSnippet; }

    public String getCodeLanguage() { return codeLanguage; }
    public void setCodeLanguage(String codeLanguage) { this.codeLanguage = codeLanguage; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
