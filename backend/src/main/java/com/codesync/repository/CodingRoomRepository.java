package com.codesync.repository;

import com.codesync.model.CodingRoom;
import com.codesync.model.Project;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CodingRoomRepository extends MongoRepository<CodingRoom, Long> {
    Optional<CodingRoom> findByRoomCode(String roomCode);
    Optional<CodingRoom> findByInviteToken(String inviteToken);
    List<CodingRoom> findByProject(Project project);
    List<CodingRoom> findByProjectAndIsActiveTrue(Project project);
    List<CodingRoom> findByIsActiveTrueAndProjectInOrderByUpdatedAtDesc(Collection<Project> projects);
    long countByIsActiveTrue();
}
