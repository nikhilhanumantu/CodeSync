package com.codesync.service;

import com.codesync.dto.DirectChatDto;
import com.codesync.model.DirectMessage;
import com.codesync.model.User;
import com.codesync.repository.DirectMessageRepository;
import com.codesync.repository.UserRepository;
import com.codesync.websocket.DirectChatWebSocketHandler;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class DirectChatService {

    private final DirectMessageRepository directMessageRepository;
    private final UserRepository userRepository;
    private final DirectChatWebSocketHandler wsHandler;

    public DirectChatService(DirectMessageRepository directMessageRepository,
                             UserRepository userRepository,
                             DirectChatWebSocketHandler wsHandler) {
        this.directMessageRepository = directMessageRepository;
        this.userRepository = userRepository;
        this.wsHandler = wsHandler;
    }

    public List<DirectChatDto.ChatUserSummary> searchUsersByUsername(String rawQuery, User currentUser) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        if (q.startsWith("@")) {
            q = q.substring(1).trim();
        }

        List<User> candidates = q.isEmpty()
                ? userRepository.findAll(PageRequest.of(0, 30)).getContent()
                : userRepository.findTop20ByUsernameContainingIgnoreCaseOrFullNameContainingIgnoreCase(q, q);

        String normalizedQ = q.toLowerCase(Locale.ROOT);
        List<User> filtered = new ArrayList<>();
        for (User u : candidates) {
            if (u.getId() == null || (currentUser != null && u.getId().equals(currentUser.getId()))) {
                continue;
            }
            if (Boolean.FALSE.equals(u.getIsActive())) {
                continue;
            }
            filtered.add(u);
        }

        if (!normalizedQ.isEmpty()) {
            filtered.sort((a, b) -> Integer.compare(scoreMatch(a, normalizedQ), scoreMatch(b, normalizedQ)));
        } else {
            filtered.sort(Comparator.comparing(User::getUsername, String.CASE_INSENSITIVE_ORDER));
        }

        List<DirectChatDto.ChatUserSummary> result = new ArrayList<>();
        for (User u : filtered) {
            result.add(toUserSummary(u));
            if (result.size() >= 25) break;
        }
        return result;
    }

    private int scoreMatch(User user, String normalizedQ) {
        String uname = user.getUsername() != null ? user.getUsername().toLowerCase(Locale.ROOT) : "";
        String fname = user.getFullName() != null ? user.getFullName().toLowerCase(Locale.ROOT) : "";
        if (uname.equals(normalizedQ)) return 0;
        if (uname.startsWith(normalizedQ)) return 1;
        if (uname.contains(normalizedQ)) return 2;
        if (fname.startsWith(normalizedQ)) return 3;
        return 4;
    }

    public List<DirectChatDto.ConversationSummary> getConversations(User currentUser) {
        List<DirectMessage> all = directMessageRepository
                .findBySenderIdOrReceiverIdOrderByCreatedAtDescIdDesc(currentUser.getId(), currentUser.getId());

        Map<Long, DirectMessage> latestByPeerId = new LinkedHashMap<>();
        for (DirectMessage dm : all) {
            Long peerId = dm.getSenderId().equals(currentUser.getId()) ? dm.getReceiverId() : dm.getSenderId();
            if (peerId != null && !latestByPeerId.containsKey(peerId)) {
                latestByPeerId.put(peerId, dm);
            }
        }

        if (latestByPeerId.isEmpty()) {
            return List.of();
        }

        Map<Long, User> peersById = new HashMap<>();
        userRepository.findAllById(latestByPeerId.keySet()).forEach(u -> peersById.put(u.getId(), u));

        List<DirectChatDto.ConversationSummary> list = new ArrayList<>();
        for (Map.Entry<Long, DirectMessage> entry : latestByPeerId.entrySet()) {
            User peer = peersById.get(entry.getKey());
            if (peer == null) continue;
            DirectMessage latest = entry.getValue();

            DirectChatDto.ConversationSummary summary = new DirectChatDto.ConversationSummary();
            summary.setPeer(toUserSummary(peer));
            summary.setLastMessage(latest.getContent());
            summary.setLastMessageType(latest.getMessageType());
            summary.setLastSenderId(latest.getSenderId());
            summary.setLastMessageAt(latest.getCreatedAt());
            String convKey = DirectMessage.buildConversationKey(currentUser.getId(), peer.getId());
            summary.setUnreadCount(directMessageRepository
                    .countByConversationKeyAndReceiverIdAndIsReadFalse(convKey, currentUser.getId()));
            list.add(summary);
        }
        return list;
    }

    public DirectChatDto.ConversationThreadResponse getConversationMessages(Long peerId, String peerUsername, User currentUser) {
        User peer = resolvePeer(peerId, peerUsername, currentUser);
        String convKey = DirectMessage.buildConversationKey(currentUser.getId(), peer.getId());

        // Mark incoming messages as read cleanly
        markConversationAsReadInternal(convKey, peer.getId(), currentUser.getId());

        List<DirectMessage> messages = directMessageRepository.findByConversationKeyOrderByCreatedAtAscIdAsc(convKey);
        Map<Long, User> participants = Map.of(
                currentUser.getId(), currentUser,
                peer.getId(), peer
        );

        List<DirectChatDto.DirectMessageResponse> dtoList = new ArrayList<>();
        for (DirectMessage dm : messages) {
            dtoList.add(toMessageResponse(dm, participants.get(dm.getSenderId())));
        }

        return new DirectChatDto.ConversationThreadResponse(toUserSummary(peer), dtoList);
    }

    public DirectChatDto.DirectMessageResponse sendMessage(DirectChatDto.SendMessageRequest request, User sender) {
        if (request == null || request.getContent() == null || request.getContent().trim().isEmpty()) {
            throw new IllegalArgumentException("Message content cannot be empty");
        }
        User receiver = resolvePeer(request.getReceiverId(), request.getReceiverUsername(), sender);

        String type = "CODE".equalsIgnoreCase(request.getMessageType()) ? "CODE" : "TEXT";
        DirectMessage msg = new DirectMessage(
                sender.getId(),
                receiver.getId(),
                request.getContent().trim(),
                type,
                request.getCodeLanguage()
        );
        DirectMessage saved = directMessageRepository.save(msg);
        DirectChatDto.DirectMessageResponse dto = toMessageResponse(saved, sender);

        wsHandler.pushDirectMessage(dto);
        return dto;
    }

    public long markConversationAsRead(Long peerId, User reader) {
        User peer = resolvePeer(peerId, null, reader);
        String convKey = DirectMessage.buildConversationKey(reader.getId(), peer.getId());
        return markConversationAsReadInternal(convKey, peer.getId(), reader.getId());
    }

    private long markConversationAsReadInternal(String convKey, Long peerId, Long readerId) {
        List<DirectMessage> unread = directMessageRepository
                .findByConversationKeyAndReceiverIdAndIsReadFalse(convKey, readerId);
        if (unread.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        for (DirectMessage dm : unread) {
            dm.setIsRead(true);
            dm.setReadAt(now);
        }
        directMessageRepository.saveAll(unread);
        wsHandler.pushReadReceipt(peerId, readerId, convKey);
        return unread.size();
    }

    private User resolvePeer(Long peerId, String peerUsername, User currentUser) {
        User peer = null;
        if (peerId != null) {
            peer = userRepository.findById(peerId)
                    .orElseThrow(() -> new NoSuchElementException("User not found with id: " + peerId));
        } else if (peerUsername != null && !peerUsername.isBlank()) {
            String clean = peerUsername.trim();
            if (clean.startsWith("@")) clean = clean.substring(1).trim();
            final String lookup = clean;
            peer = userRepository.findByUsername(lookup)
                    .orElseThrow(() -> new NoSuchElementException("User not found: " + lookup));
        } else {
            throw new IllegalArgumentException("Either receiverId or receiverUsername is required");
        }

        if (currentUser != null && peer.getId().equals(currentUser.getId())) {
            throw new IllegalArgumentException("You cannot send a direct message to yourself");
        }
        return peer;
    }

    private DirectChatDto.ChatUserSummary toUserSummary(User u) {
        return new DirectChatDto.ChatUserSummary(
                u.getId(),
                u.getUsername(),
                u.getFullName(),
                u.getAvatarUrl(),
                u.getBio(),
                wsHandler.isUserOnline(u.getId())
        );
    }

    private DirectChatDto.DirectMessageResponse toMessageResponse(DirectMessage dm, User sender) {
        DirectChatDto.DirectMessageResponse res = new DirectChatDto.DirectMessageResponse();
        res.setId(dm.getId());
        res.setConversationKey(dm.getConversationKey());
        res.setSenderId(dm.getSenderId());
        res.setReceiverId(dm.getReceiverId());
        if (sender != null) {
            res.setSenderUsername(sender.getUsername());
            res.setSenderFullName(sender.getFullName());
            res.setSenderAvatarUrl(sender.getAvatarUrl());
        }
        res.setContent(dm.getContent());
        res.setMessageType(dm.getMessageType());
        res.setCodeLanguage(dm.getCodeLanguage());
        res.setRead(Boolean.TRUE.equals(dm.getIsRead()));
        res.setReadAt(dm.getReadAt());
        res.setCreatedAt(dm.getCreatedAt());
        return res;
    }
}
