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
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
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
    private final MongoTemplate mongoTemplate;

    private final Map<Long, Set<WebSocketSession>> userSessions = new ConcurrentHashMap<>();
    private final Map<String, User> sessionUsers = new ConcurrentHashMap<>();

    public DirectChatWebSocketHandler(JwtTokenProvider tokenProvider,
                                      UserRepository userRepository,
                                      MongoTemplate mongoTemplate) {
        this.tokenProvider = tokenProvider;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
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
        if (userId == null || userSessions.size() <= 1) {
            return;
        }
        Set<Long> allowedRecipients = findPresenceRecipients(userId);
        if (allowedRecipients.isEmpty()) {
            return;
        }
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("type", "PRESENCE");
        envelope.put("userId", userId);
        envelope.put("username", username);
        envelope.put("online", online);
        for (Long uid : userSessions.keySet()) {
            if (!uid.equals(userId) && allowedRecipients.contains(uid)) {
                sendToUser(uid, envelope);
            }
        }
    }

    private Set<Long> findPresenceRecipients(Long userId) {
        Set<Long> peers = new HashSet<>();
        try {
            // 1. Direct message conversation partners
            Query dmQuery = new Query(new Criteria().orOperator(
                    Criteria.where("sender_id").is(userId),
                    Criteria.where("receiver_id").is(userId)));
            dmQuery.fields().include("sender_id", "receiver_id");
            for (org.bson.Document doc : mongoTemplate.find(dmQuery, org.bson.Document.class, "direct_messages")) {
                Long s = toLong(doc.get("sender_id"));
                Long r = toLong(doc.get("receiver_id"));
                if (s != null && !s.equals(userId)) peers.add(s);
                if (r != null && !r.equals(userId)) peers.add(r);
            }

            // 2. Shared project collaborators (including project owners)
            Set<Long> projectIds = new HashSet<>();
            Query ownProjQ = new Query(Criteria.where("owner").is(userId));
            ownProjQ.fields().include("_id");
            for (org.bson.Document doc : mongoTemplate.find(ownProjQ, org.bson.Document.class, "projects")) {
                Long pid = toLong(doc.get("_id"));
                if (pid != null) projectIds.add(pid);
            }
            Query memProjQ = new Query(Criteria.where("user").is(userId));
            memProjQ.fields().include("project");
            for (org.bson.Document doc : mongoTemplate.find(memProjQ, org.bson.Document.class, "project_members")) {
                Long pid = toLong(doc.get("project"));
                if (pid != null) projectIds.add(pid);
            }
            if (!projectIds.isEmpty()) {
                Query ownersQ = new Query(Criteria.where("_id").in(projectIds));
                ownersQ.fields().include("owner");
                for (org.bson.Document doc : mongoTemplate.find(ownersQ, org.bson.Document.class, "projects")) {
                    Long oid = toLong(doc.get("owner"));
                    if (oid != null && !oid.equals(userId)) peers.add(oid);
                }
                Query membersQ = new Query(Criteria.where("project").in(projectIds));
                membersQ.fields().include("user");
                for (org.bson.Document doc : mongoTemplate.find(membersQ, org.bson.Document.class, "project_members")) {
                    Long mid = toLong(doc.get("user"));
                    if (mid != null && !mid.equals(userId)) peers.add(mid);
                }
            }

            // 3. Shared room participants
            Set<Long> roomIds = new HashSet<>();
            Query hostRoomQ = new Query(Criteria.where("host_user").is(userId));
            hostRoomQ.fields().include("_id");
            for (org.bson.Document doc : mongoTemplate.find(hostRoomQ, org.bson.Document.class, "coding_rooms")) {
                Long rid = toLong(doc.get("_id"));
                if (rid != null) roomIds.add(rid);
            }
            Query rmUserQ = new Query(Criteria.where("user").is(userId));
            rmUserQ.fields().include("room");
            for (org.bson.Document doc : mongoTemplate.find(rmUserQ, org.bson.Document.class, "room_members")) {
                Long rid = toLong(doc.get("room"));
                if (rid != null) roomIds.add(rid);
            }
            if (!roomIds.isEmpty()) {
                Query roomHostsQ = new Query(Criteria.where("_id").in(roomIds));
                roomHostsQ.fields().include("host_user");
                for (org.bson.Document doc : mongoTemplate.find(roomHostsQ, org.bson.Document.class, "coding_rooms")) {
                    Long hid = toLong(doc.get("host_user"));
                    if (hid != null && !hid.equals(userId)) peers.add(hid);
                }
                Query roomMembersQ = new Query(Criteria.where("room").in(roomIds));
                roomMembersQ.fields().include("user");
                for (org.bson.Document doc : mongoTemplate.find(roomMembersQ, org.bson.Document.class, "room_members")) {
                    Long mid = toLong(doc.get("user"));
                    if (mid != null && !mid.equals(userId)) peers.add(mid);
                }
            }
        } catch (Exception ex) {
            log.debug("Failed resolving presence recipients for user {}: {}", userId, ex.getMessage());
        }
        return peers;
    }

    private Long toLong(Object val) {
        if (val instanceof Number n) {
            return n.longValue();
        }
        if (val instanceof org.bson.Document d) {
            Object id = d.get("$id");
            if (id instanceof Number n) {
                return n.longValue();
            }
        }
        return null;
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
