package com.codesync.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

@Document(collection = "direct_messages")
public class DirectMessage {

    @Id
    private Long id;

    @Indexed
    @Field("conversation_key")
    private String conversationKey;

    @Indexed
    @Field("sender_id")
    private Long senderId;

    @Indexed
    @Field("receiver_id")
    private Long receiverId;

    private String content;

    @Field("message_type")
    private String messageType = "TEXT"; // TEXT, CODE

    @Field("code_language")
    private String codeLanguage;

    @Field("is_read")
    private Boolean isRead = false;

    @Field("read_at")
    private LocalDateTime readAt;

    @Field("created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    public DirectMessage() {}

    public DirectMessage(Long senderId, Long receiverId, String content, String messageType, String codeLanguage) {
        this.senderId = senderId;
        this.receiverId = receiverId;
        this.conversationKey = buildConversationKey(senderId, receiverId);
        this.content = content;
        this.messageType = (messageType != null && !messageType.isBlank()) ? messageType : "TEXT";
        this.codeLanguage = codeLanguage;
        this.isRead = false;
        this.createdAt = LocalDateTime.now();
    }

    public static String buildConversationKey(Long userA, Long userB) {
        if (userA == null || userB == null) {
            throw new IllegalArgumentException("Sender and receiver IDs are required");
        }
        long min = Math.min(userA, userB);
        long max = Math.max(userA, userB);
        return min + ":" + max;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getConversationKey() { return conversationKey; }
    public void setConversationKey(String conversationKey) { this.conversationKey = conversationKey; }

    public Long getSenderId() { return senderId; }
    public void setSenderId(Long senderId) { this.senderId = senderId; }

    public Long getReceiverId() { return receiverId; }
    public void setReceiverId(Long receiverId) { this.receiverId = receiverId; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getMessageType() { return messageType; }
    public void setMessageType(String messageType) { this.messageType = messageType; }

    public String getCodeLanguage() { return codeLanguage; }
    public void setCodeLanguage(String codeLanguage) { this.codeLanguage = codeLanguage; }

    public Boolean getIsRead() { return isRead; }
    public void setIsRead(Boolean isRead) { this.isRead = isRead; }

    public LocalDateTime getReadAt() { return readAt; }
    public void setReadAt(LocalDateTime readAt) { this.readAt = readAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
