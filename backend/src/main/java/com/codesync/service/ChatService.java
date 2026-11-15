package com.codesync.service;

import com.codesync.model.ChatMessage;
import com.codesync.model.CodingRoom;
import com.codesync.model.User;
import com.codesync.repository.ChatMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class ChatService {

    private final ChatMessageRepository chatMessageRepository;
    private final RoomService roomService;

    public ChatService(ChatMessageRepository chatMessageRepository, RoomService roomService) {
        this.chatMessageRepository = chatMessageRepository;
        this.roomService = roomService;
    }

    @Transactional
    public ChatMessage postMessage(String roomCode, User user, String message, String messageType, String codeSnippet) {
        CodingRoom room = roomService.getRoomByCode(roomCode);
        ChatMessage msg = new ChatMessage(room, user, message, messageType, codeSnippet);
        return chatMessageRepository.save(msg);
    }

    @Transactional(readOnly = true)
    public List<ChatMessage> getRecentMessages(String roomCode) {
        CodingRoom room = roomService.getRoomByCode(roomCode);
        return chatMessageRepository.findTop50ByRoomOrderByCreatedAtAsc(room);
    }
}
