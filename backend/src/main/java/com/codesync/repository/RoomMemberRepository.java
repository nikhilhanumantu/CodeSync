package com.codesync.repository;

import com.codesync.model.CodingRoom;
import com.codesync.model.RoomMember;
import com.codesync.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface RoomMemberRepository extends MongoRepository<RoomMember, Long> {
    List<RoomMember> findByRoom(CodingRoom room);
    List<RoomMember> findByRoomAndIsOnlineTrue(CodingRoom room);
    Optional<RoomMember> findByRoomAndUser(CodingRoom room, User user);
    void deleteByRoomAndUser(CodingRoom room, User user);
    void deleteByRoom(CodingRoom room);
}
