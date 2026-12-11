package com.codesync.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class DirectChatDto {

    public static class ChatUserSummary {
        private Long id;
        private String username;
        private String fullName;
        private String avatarUrl;
        private String bio;
        private boolean online;

        public ChatUserSummary() {}

        public ChatUserSummary(Long id, String username, String fullName, String avatarUrl, String bio, boolean online) {
            this.id = id;
            this.username = username;
            this.fullName = fullName;
            this.avatarUrl = avatarUrl;
            this.bio = bio;
            this.online = online;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }

        public String getFullName() { return fullName; }
        public void setFullName(String fullName) { this.fullName = fullName; }

        public String getAvatarUrl() { return avatarUrl; }
        public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

        public String getBio() { return bio; }
        public void setBio(String bio) { this.bio = bio; }

        public boolean isOnline() { return online; }
        public void setOnline(boolean online) { this.online = online; }
    }

    public static class DirectMessageResponse {
        private Long id;
        private String conversationKey;
        private Long senderId;
        private Long receiverId;
        private String senderUsername;
        private String senderFullName;
        private String senderAvatarUrl;
        private String content;
        private String messageType;
        private String codeLanguage;
        private boolean read;
        private LocalDateTime readAt;
        private LocalDateTime createdAt;

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public String getConversationKey() { return conversationKey; }
        public void setConversationKey(String conversationKey) { this.conversationKey = conversationKey; }

        public Long getSenderId() { return senderId; }
        public void setSenderId(Long senderId) { this.senderId = senderId; }

        public Long getReceiverId() { return receiverId; }
        public void setReceiverId(Long receiverId) { this.receiverId = receiverId; }

        public String getSenderUsername() { return senderUsername; }
        public void setSenderUsername(String senderUsername) { this.senderUsername = senderUsername; }

        public String getSenderFullName() { return senderFullName; }
        public void setSenderFullName(String senderFullName) { this.senderFullName = senderFullName; }

        public String getSenderAvatarUrl() { return senderAvatarUrl; }
        public void setSenderAvatarUrl(String senderAvatarUrl) { this.senderAvatarUrl = senderAvatarUrl; }

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }

        public String getMessageType() { return messageType; }
        public void setMessageType(String messageType) { this.messageType = messageType; }

        public String getCodeLanguage() { return codeLanguage; }
        public void setCodeLanguage(String codeLanguage) { this.codeLanguage = codeLanguage; }

        public boolean isRead() { return read; }
        public void setRead(boolean read) { this.read = read; }

        public LocalDateTime getReadAt() { return readAt; }
        public void setReadAt(LocalDateTime readAt) { this.readAt = readAt; }

        public LocalDateTime getCreatedAt() { return createdAt; }
        public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    }

    public static class ConversationSummary {
        private ChatUserSummary peer;
        private String lastMessage;
        private String lastMessageType;
        private Long lastSenderId;
        private LocalDateTime lastMessageAt;
        private long unreadCount;

        public ChatUserSummary getPeer() { return peer; }
        public void setPeer(ChatUserSummary peer) { this.peer = peer; }

        public String getLastMessage() { return lastMessage; }
        public void setLastMessage(String lastMessage) { this.lastMessage = lastMessage; }

        public String getLastMessageType() { return lastMessageType; }
        public void setLastMessageType(String lastMessageType) { this.lastMessageType = lastMessageType; }

        public Long getLastSenderId() { return lastSenderId; }
        public void setLastSenderId(Long lastSenderId) { this.lastSenderId = lastSenderId; }

        public LocalDateTime getLastMessageAt() { return lastMessageAt; }
        public void setLastMessageAt(LocalDateTime lastMessageAt) { this.lastMessageAt = lastMessageAt; }

        public long getUnreadCount() { return unreadCount; }
        public void setUnreadCount(long unreadCount) { this.unreadCount = unreadCount; }
    }

    public static class ConversationThreadResponse {
        private ChatUserSummary peer;
        private List<DirectMessageResponse> messages;

        public ConversationThreadResponse() {}

        public ConversationThreadResponse(ChatUserSummary peer, List<DirectMessageResponse> messages) {
            this.peer = peer;
            this.messages = messages;
        }

        public ChatUserSummary getPeer() { return peer; }
        public void setPeer(ChatUserSummary peer) { this.peer = peer; }

        public List<DirectMessageResponse> getMessages() { return messages; }
        public void setMessages(List<DirectMessageResponse> messages) { this.messages = messages; }
    }

    public static class SendMessageRequest {
        private Long receiverId;
        private String receiverUsername;

        @NotBlank(message = "Message content cannot be empty")
        @Size(max = 8000, message = "Message exceeds 8000 characters")
        private String content;

        private String messageType = "TEXT";
        private String codeLanguage;

        public Long getReceiverId() { return receiverId; }
        public void setReceiverId(Long receiverId) { this.receiverId = receiverId; }

        public String getReceiverUsername() { return receiverUsername; }
        public void setReceiverUsername(String receiverUsername) { this.receiverUsername = receiverUsername; }

        public String getContent() { return content; }
        public void setContent(String content) { this.content = content; }

        public String getMessageType() { return messageType; }
        public void setMessageType(String messageType) { this.messageType = messageType; }

        public String getCodeLanguage() { return codeLanguage; }
        public void setCodeLanguage(String codeLanguage) { this.codeLanguage = codeLanguage; }
    }
}
