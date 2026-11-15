package com.codesync.websocket;

import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.security.JwtTokenProvider;
import com.codesync.service.ChatService;
import com.codesync.service.RoomService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class CollaborationWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(CollaborationWebSocketHandler.class);
    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final JwtTokenProvider tokenProvider;
    private final UserRepository userRepository;
    private final RoomService roomService;
    private final ChatService chatService;

    // Map: roomCode -> Set of active WebSocketSessions
    private final Map<String, Set<WebSocketSession>> roomSessions = new ConcurrentHashMap<>();
    // Map: sessionId -> User
    private final Map<String, User> sessionUsers = new ConcurrentHashMap<>();
    // Map: sessionId -> roomCode
    private final Map<String, String> sessionRooms = new ConcurrentHashMap<>();

    public CollaborationWebSocketHandler(JwtTokenProvider tokenProvider, UserRepository userRepository,
                                         RoomService roomService, ChatService chatService) {
        this.tokenProvider = tokenProvider;
        this.userRepository = userRepository;
        this.roomService = roomService;
        this.chatService = chatService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        URI uri = session.getUri();
        String token = extractQueryParam(uri, "token");
        String roomCode = extractQueryParam(uri, "room");

        if (token != null && tokenProvider.validateToken(token)) {
            String username = tokenProvider.getUsernameFromJwt(token);
            userRepository.findByUsername(username).ifPresent(user -> {
                sessionUsers.put(session.getId(), user);
            });
        }

        if (roomCode != null) {
            joinRoom(session, roomCode);
        }
        log.info("WebSocket connected: sessionId={}, room={}", session.getId(), roomCode);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        CollaborationMessage msg = objectMapper.readValue(payload, CollaborationMessage.class);

        User user = sessionUsers.get(session.getId());
        if (user != null) {
            msg.setSenderUsername(user.getUsername());
            msg.setSenderUserId(user.getId());
            msg.setSenderAvatar(user.getAvatarUrl());
        }

        String roomCode = msg.getRoomCode();
        if (roomCode == null) {
            roomCode = sessionRooms.get(session.getId());
        }

        if (roomCode == null) {
            return;
        }

        switch (msg.getType()) {
            case "JOIN_ROOM":
                joinRoom(session, roomCode);
                msg.setType("USER_JOINED");
                broadcastToRoom(roomCode, msg, session);
                break;

            case "CURSOR_UPDATE":
                if (user != null && msg.getCursorLine() != null && msg.getCursorCol() != null) {
                    roomService.updateCursor(roomCode, user, msg.getCursorLine(), msg.getCursorCol());
                }
                // Broadcast cursor to other users in the room
                broadcastToRoom(roomCode, msg, session);
                break;

            case "SYNC_UPDATE":
                // Broadcast CRDT or incremental code updates
                broadcastToRoom(roomCode, msg, session);
                break;

            case "CHAT_MESSAGE":
                if (user != null && msg.getPayload() != null && !msg.getPayload().isBlank()) {
                    chatService.postMessage(roomCode, user, msg.getPayload(), "TEXT", null);
                }
                broadcastToRoom(roomCode, msg, session);
                break;

            case "LEAVE_ROOM":
                leaveRoom(session);
                msg.setType("USER_LEFT");
                broadcastToRoom(roomCode, msg, session);
                break;

            default:
                broadcastToRoom(roomCode, msg, session);
                break;
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        leaveRoom(session);
        sessionUsers.remove(session.getId());
        log.info("WebSocket disconnected: sessionId={}", session.getId());
    }

    private void joinRoom(WebSocketSession session, String roomCode) {
        sessionRooms.put(session.getId(), roomCode);
        roomSessions.computeIfAbsent(roomCode, k -> ConcurrentHashMap.newKeySet()).add(session);
        User user = sessionUsers.get(session.getId());
        if (user != null) {
            try {
                roomService.joinRoom(roomCode, user);
            } catch (Exception ignored) {}
        }
    }

    private void leaveRoom(WebSocketSession session) {
        String roomCode = sessionRooms.remove(session.getId());
        if (roomCode != null) {
            Set<WebSocketSession> sessions = roomSessions.get(roomCode);
            if (sessions != null) {
                sessions.remove(session);
                if (sessions.isEmpty()) {
                    roomSessions.remove(roomCode);
                }
            }
            User user = sessionUsers.get(session.getId());
            if (user != null) {
                try {
                    roomService.leaveRoom(roomCode, user);
                } catch (Exception ignored) {}
            }
        }
    }

    private void broadcastToRoom(String roomCode, CollaborationMessage message, WebSocketSession excludeSession) {
        Set<WebSocketSession> sessions = roomSessions.get(roomCode);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }

        try {
            String json = objectMapper.writeValueAsString(message);
            TextMessage textMessage = new TextMessage(json);

            for (WebSocketSession s : sessions) {
                if (s.isOpen() && (excludeSession == null || !s.getId().equals(excludeSession.getId()))) {
                    try {
                        synchronized (s) {
                            s.sendMessage(textMessage);
                        }
                    } catch (IOException e) {
                        log.error("Failed to send WebSocket message to session {}", s.getId(), e);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Broadcast serialization error", e);
        }
    }

    private String extractQueryParam(URI uri, String key) {
        if (uri == null || uri.getQuery() == null) return null;
        for (String param : uri.getQuery().split("&")) {
            String[] pair = param.split("=");
            if (pair.length == 2 && pair[0].equalsIgnoreCase(key)) {
                return pair[1];
            }
        }
        return null;
    }
}
