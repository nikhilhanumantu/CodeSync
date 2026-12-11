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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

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
    // Map: sessionId -> active file path
    private final Map<String, String> sessionFiles = new ConcurrentHashMap<>();
    // Map: sessionId -> cursor color
    private final Map<String, String> sessionColors = new ConcurrentHashMap<>();
    // Map: sessionId -> resolved project Role (avoids blocking every keystroke/cursor frame on MongoDB Atlas)
    private final Map<String, Role> sessionRoles = new ConcurrentHashMap<>();

    private final ExecutorService presencePersistExecutor = Executors.newCachedThreadPool(new ThreadFactory() {
        private int count = 1;

        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "codesync-ws-persist-" + count++);
            t.setDaemon(true);
            return t;
        }
    });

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

        Role effectiveRole;
        try {
            CodingRoom room = roomService.getRoomByCode(roomCode);
            projectService.checkPermission(room.getProject(), user, Role.VIEWER);
            effectiveRole = roomService.resolveProjectRole(room.getProject(), user);
        } catch (Exception ex) {
            log.warn("Rejected unauthorized WebSocket connection for user={} room={}: {}", username, roomCode, ex.getMessage());
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        sessionUsers.put(session.getId(), user);
        sessionRoles.put(session.getId(), effectiveRole);
        joinRoom(session, roomCode);
        sendExistingPeersToSession(session, roomCode);
        log.info("WebSocket connected: sessionId={}, user={}, role={}, room={}", session.getId(), user.getUsername(), effectiveRole, roomCode);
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

        Role role = sessionRoles.get(session.getId());
        if (role == null) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }

        switch (msg.getType()) {
            case "JOIN_ROOM":
                if (msg.getFilePath() != null && !msg.getFilePath().isBlank()) {
                    sessionFiles.put(session.getId(), msg.getFilePath());
                }
                if (msg.getSenderColor() != null && !msg.getSenderColor().isBlank()) {
                    sessionColors.put(session.getId(), msg.getSenderColor());
                }
                joinRoom(session, roomCode);
                msg.setType("USER_JOINED");
                broadcastToRoom(roomCode, msg, session);
                break;

            case "ACTIVE_FILE_CHANGE":
                if (msg.getFilePath() != null && !msg.getFilePath().isBlank()) {
                    sessionFiles.put(session.getId(), msg.getFilePath());
                }
                broadcastToRoom(roomCode, msg, session);
                break;

            case "CURSOR_UPDATE":
                // Broadcast cursor immediately in-memory to peers
                broadcastToRoom(roomCode, msg, session);
                break;

            case "SYNC_UPDATE":
                if (role == Role.VIEWER) {
                    return;
                }
                // Relay Yjs CRDT / incremental code updates with sub-millisecond latency
                broadcastToRoom(roomCode, msg, session);
                break;

            case "FILE_TREE_CHANGED":
                if (role == Role.VIEWER) {
                    return;
                }
                broadcastToRoom(roomCode, msg, session);
                break;

            case "CHAT_MESSAGE":
                if (role == Role.VIEWER) {
                    return;
                }
                broadcastToRoom(roomCode, msg, session);
                if (msg.getPayload() != null && !msg.getPayload().isBlank()) {
                    final String chatText = msg.getPayload();
                    presencePersistExecutor.submit(() -> {
                        try {
                            chatService.postMessage(roomCode, user, chatText, "TEXT", null);
                        } catch (Exception e) {
                            log.warn("Failed to persist room chat message: {}", e.getMessage());
                        }
                    });
                }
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
        String roomCode = sessionRooms.get(session.getId());
        User user = sessionUsers.get(session.getId());
        sessionFiles.remove(session.getId());
        sessionColors.remove(session.getId());
        sessionRoles.remove(session.getId());
        leaveRoom(session);
        sessionUsers.remove(session.getId());
        if (roomCode != null && user != null) {
            CollaborationMessage leftMsg = new CollaborationMessage();
            leftMsg.setType("USER_LEFT");
            leftMsg.setRoomCode(roomCode);
            leftMsg.setSenderUserId(user.getId());
            leftMsg.setSenderUsername(user.getUsername());
            leftMsg.setSenderAvatar(user.getAvatarUrl());
            broadcastToRoom(roomCode, leftMsg, session);
        }
        log.info("WebSocket disconnected: sessionId={}", session.getId());
    }

    private void joinRoom(WebSocketSession session, String roomCode) {
        String previousRoom = sessionRooms.put(session.getId(), roomCode);
        Set<WebSocketSession> sessions = roomSessions.computeIfAbsent(roomCode, k -> ConcurrentHashMap.newKeySet());
        boolean newlyAdded = sessions.add(session);
        User user = sessionUsers.get(session.getId());
        if (user != null && (newlyAdded || !roomCode.equals(previousRoom))) {
            presencePersistExecutor.submit(() -> {
                try {
                    roomService.joinRoom(roomCode, user);
                } catch (Exception ignored) {}
            });
        }
    }

    private void sendExistingPeersToSession(WebSocketSession targetSession, String roomCode) {
        Set<WebSocketSession> sessions = roomSessions.get(roomCode);
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        for (WebSocketSession peerSession : sessions) {
            if (!peerSession.isOpen() || peerSession.getId().equals(targetSession.getId())) {
                continue;
            }
            User peerUser = sessionUsers.get(peerSession.getId());
            if (peerUser == null) {
                continue;
            }
            CollaborationMessage peerMsg = new CollaborationMessage();
            peerMsg.setType("USER_JOINED");
            peerMsg.setRoomCode(roomCode);
            peerMsg.setSenderUserId(peerUser.getId());
            peerMsg.setSenderUsername(peerUser.getUsername());
            peerMsg.setSenderAvatar(peerUser.getAvatarUrl());
            peerMsg.setSenderColor(sessionColors.get(peerSession.getId()));
            peerMsg.setFilePath(sessionFiles.get(peerSession.getId()));
            try {
                String json = objectMapper.writeValueAsString(peerMsg);
                synchronized (targetSession) {
                    targetSession.sendMessage(new TextMessage(json));
                }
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
                presencePersistExecutor.submit(() -> {
                    try {
                        roomService.leaveRoom(roomCode, user);
                    } catch (Exception ignored) {}
                });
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
                            if (s.isOpen()) {
                                s.sendMessage(textMessage);
                            }
                        }
                    } catch (IOException | IllegalStateException e) {
                        log.debug("Skipped WebSocket send to closing session {}: {}", s.getId(), e.getMessage());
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
