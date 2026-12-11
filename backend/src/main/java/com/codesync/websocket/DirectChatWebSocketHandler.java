package com.codesync.websocket;

import com.codesync.dto.DirectChatDto;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.security.JwtTokenProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class DirectChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(DirectChatWebSocketHandler.class);
    private final ObjectMapper objectMapper;
    private final JwtTokenProvider tokenProvider;
    private final UserRepository userRepository;

    private final Map<Long, Set<WebSocketSession>> userSessions = new ConcurrentHashMap<>();
    private final Map<String, User> sessionUsers = new ConcurrentHashMap<>();

    public DirectChatWebSocketHandler(JwtTokenProvider tokenProvider, UserRepository userRepository) {
        this.tokenProvider = tokenProvider;
        this.userRepository = userRepository;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = extractQueryParam(session.getUri(), "token");
        if (token == null || !tokenProvider.validateToken(token) || !tokenProvider.isAccessToken(token)) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        String username = tokenProvider.getUsernameFromJwt(token);
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null || user.getId() == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        sessionUsers.put(session.getId(), user);
        Set<WebSocketSession> sessions = userSessions.computeIfAbsent(user.getId(), k -> ConcurrentHashMap.newKeySet());
        boolean becameOnline = sessions.isEmpty();
        sessions.add(session);

        if (becameOnline) {
            broadcastPresence(user.getId(), user.getUsername(), true);
        }
        log.debug("Direct chat WS connected: user={}, session={}", user.getUsername(), session.getId());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        User sender = sessionUsers.get(session.getId());
        if (sender == null || sender.getId() == null) return;

        try {
            JsonNode node = objectMapper.readTree(message.getPayload());
            String type = node.path("type").asText("");
            if ("TYPING".equals(type) && node.has("receiverId")) {
                long receiverId = node.path("receiverId").asLong(-1L);
                boolean isTyping = node.path("isTyping").asBoolean(false);
                if (receiverId > 0) {
                    Map<String, Object> payload = new LinkedHashMap<>();
                    payload.put("type", "TYPING");
                    payload.put("senderId", sender.getId());
                    payload.put("senderUsername", sender.getUsername());
                    payload.put("receiverId", receiverId);
                    payload.put("isTyping", isTyping);
                    sendToUser(receiverId, payload);
                }
            }
        } catch (Exception e) {
            log.debug("Ignored invalid direct-chat WS message: {}", e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        User user = sessionUsers.remove(session.getId());
        if (user != null && user.getId() != null) {
            Set<WebSocketSession> sessions = userSessions.get(user.getId());
            if (sessions != null) {
                sessions.remove(session);
                if (sessions.isEmpty()) {
                    userSessions.remove(user.getId());
                    broadcastPresence(user.getId(), user.getUsername(), false);
                }
            }
        }
    }

    public boolean isUserOnline(Long userId) {
        if (userId == null) return false;
        Set<WebSocketSession> sessions = userSessions.get(userId);
        return sessions != null && sessions.stream().anyMatch(WebSocketSession::isOpen);
    }

    public void pushDirectMessage(DirectChatDto.DirectMessageResponse dto) {
        if (dto == null) return;
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", "DIRECT_MESSAGE");
        envelope.put("message", dto);
        if (dto.getReceiverId() != null) {
            sendToUser(dto.getReceiverId(), envelope);
        }
        if (dto.getSenderId() != null && !dto.getSenderId().equals(dto.getReceiverId())) {
            sendToUser(dto.getSenderId(), envelope);
        }
    }

    public void pushReadReceipt(Long targetUserId, Long readerId, String conversationKey) {
        if (targetUserId == null) return;
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", "READ_RECEIPT");
        envelope.put("readerId", readerId);
        envelope.put("conversationKey", conversationKey);
        sendToUser(targetUserId, envelope);
    }

    private void broadcastPresence(Long userId, String username, boolean online) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", "PRESENCE");
        envelope.put("userId", userId);
        envelope.put("username", username);
        envelope.put("online", online);
        for (Long uid : userSessions.keySet()) {
            if (!uid.equals(userId)) {
                sendToUser(uid, envelope);
            }
        }
    }

    private void sendToUser(Long userId, Object payload) {
        Set<WebSocketSession> sessions = userSessions.get(userId);
        if (sessions == null || sessions.isEmpty()) return;
        try {
            String json = objectMapper.writeValueAsString(payload);
            TextMessage msg = new TextMessage(json);
            for (WebSocketSession s : sessions) {
                if (s.isOpen()) {
                    synchronized (s) {
                        s.sendMessage(msg);
                    }
                }
            }
        } catch (IOException e) {
            log.debug("Failed sending direct-chat WS message to user {}: {}", userId, e.getMessage());
        }
    }

    private String extractQueryParam(URI uri, String key) {
        if (uri == null || uri.getRawQuery() == null) return null;
        for (String param : uri.getRawQuery().split("&")) {
            String[] pair = param.split("=", 2);
            if (pair.length == 2 && URLDecoder.decode(pair[0], StandardCharsets.UTF_8).equals(key)) {
                return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
