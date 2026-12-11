package com.codesync.repository;

import com.codesync.model.ChatMessage;
import com.codesync.model.CodingRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ChatMessageRepository extends MongoRepository<ChatMessage, Long> {
    List<ChatMessage> findByRoomOrderByCreatedAtAsc(CodingRoom room, Pageable pageable);
    List<ChatMessage> findTop50ByRoomOrderByCreatedAtAsc(CodingRoom room);
    void deleteByRoom(CodingRoom room);
}
