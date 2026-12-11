package com.codesync.repository;

import com.codesync.model.DirectMessage;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DirectMessageRepository extends MongoRepository<DirectMessage, Long> {
    List<DirectMessage> findByConversationKeyOrderByCreatedAtAscIdAsc(String conversationKey);
    List<DirectMessage> findBySenderIdOrReceiverIdOrderByCreatedAtDescIdDesc(Long senderId, Long receiverId);
    List<DirectMessage> findByConversationKeyAndReceiverIdAndIsReadFalse(String conversationKey, Long receiverId);
    long countByConversationKeyAndReceiverIdAndIsReadFalse(String conversationKey, Long receiverId);
}
