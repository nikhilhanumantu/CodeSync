package com.codesync.websocket;

import com.codesync.model.CodingRoom;
import com.codesync.model.Role;
import com.codesync.model.User;
import com.codesync.repository.UserRepository;
import com.codesync.security.JwtTokenProvider;
import com.codesync.service.ChatService;
import com.codesync.service.ProjectService;
import com.codesync.service.RoomService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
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
    private final ProjectService projectService;

    // Map: roomCode -> Set of active WebSocketSessions
    private final Map<String, Set<WebSocketSession>> roomSessions = new ConcurrentHashMap<>();
    // Map: sessionId -> User
    private final Map<String, User> sessionUsers = new ConcurrentHashMap<>();
    // Map: sessionId -> roomCode
    private final Map<String, String> sessionRooms = new ConcurrentHashMap<>();

    public CollaborationWebSocketHandler(JwtTokenProvider tokenProvider, UserRepository userRepository,
                                         RoomService roomService, ChatService chatService,
                                         ProjectService projectService) {
        this.tokenProvider = tokenProvider;
        this.userRepository = userRepository;
        this.roomService = roomService;
        this.chatService = chatService;
        this.projectService = projectService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        URI uri = session.getUri();
        String token = extractQueryParam(uri, "token");
        String roomCode = extractQueryParam(uri, "room");

        if (token == null || !tokenProvider.validateToken(token) || !tokenProvider.isAccessToken(token)) {
            log.warn("Rejected unauthenticated WebSocket connection: sessionId={}", session.getId());
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        String username = tokenProvider.getUsernameFromJwt(token);
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null || roomCode == null || roomCode.isBlank()) {
            log.warn("Rejected WebSocket connection (missing user or room): sessionId={}", session.getId());
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        try {
            CodingRoom room = roomService.getRoomByCode(roomCode);
            projectService.checkPermission(room.getProject(), user, Role.VIEWER);
        } catch (Exception ex) {
            log.warn("Rejected unauthorized WebSocket connection for user={} room={}: {}", username, roomCode, ex.getMessage());
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        sessionUsers.put(session.getId(), user);
        joinRoom(session, roomCode);
        log.info("WebSocket connected: sessionId={}, user={}, room={}", session.getId(), user.getUsername(), roomCode);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        User user = sessionUsers.get(session.getId());
        if (user == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        String payload = message.getPayload();
        CollaborationMessage msg = objectMapper.readValue(payload, CollaborationMessage.class);

        msg.setSenderUsername(user.getUsername());
        msg.setSenderUserId(user.getId());
        msg.setSenderAvatar(user.getAvatarUrl());

        String authorizedRoom = sessionRooms.get(session.getId());
        String roomCode = msg.getRoomCode() != null ? msg.getRoomCode() : authorizedRoom;
        if (roomCode == null || (authorizedRoom != null && !authorizedRoom.equals(roomCode))) {
            return;
        }

        CodingRoom room;
        try {
            room = roomService.getRoomByCode(roomCode);
            projectService.checkPermission(room.getProject(), user, Role.VIEWER);
        } catch (Exception ex) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        switch (msg.getType()) {
            case "JOIN_ROOM":
                joinRoom(session, roomCode);
                msg.setType("USER_JOINED");
                broadcastToRoom(roomCode, msg, session);
                break;

            case "CURSOR_UPDATE":
                if (msg.getCursorLine() != null && msg.getCursorCol() != null) {
                    roomService.updateCursor(roomCode, user, msg.getCursorLine(), msg.getCursorCol());
                }
                // Broadcast cursor to other users in the room
                broadcastToRoom(roomCode, msg, session);
                break;

            case "SYNC_UPDATE":
                projectService.checkPermission(room.getProject(), user, Role.EDITOR);
                // Broadcast CRDT or incremental code updates
                broadcastToRoom(roomCode, msg, session);
                break;

            case "CHAT_MESSAGE":
                projectService.checkPermission(room.getProject(), user, Role.EDITOR);
                if (msg.getPayload() != null && !msg.getPayload().isBlank()) {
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
        if (uri == null || uri.getRawQuery() == null) return null;
        for (String param : uri.getRawQuery().split("&")) {
            String[] pair = param.split("=", 2);
            if (pair.length == 2 && URLDecoder.decode(pair[0], StandardCharsets.UTF_8).equalsIgnoreCase(key)) {
                return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
