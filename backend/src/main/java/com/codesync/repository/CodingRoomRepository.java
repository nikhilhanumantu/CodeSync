package com.codesync.repository;

import com.codesync.model.CodingRoom;
import com.codesync.model.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface CodingRoomRepository extends JpaRepository<CodingRoom, Long> {
    Optional<CodingRoom> findByRoomCode(String roomCode);
    Optional<CodingRoom> findByInviteToken(String inviteToken);
    List<CodingRoom> findByProject(Project project);
    List<CodingRoom> findByProjectAndIsActiveTrue(Project project);
    
    @Query("SELECT r FROM CodingRoom r WHERE r.isActive = true AND (r.project.owner.id = :userId OR EXISTS (SELECT pm FROM ProjectMember pm WHERE pm.project = r.project AND pm.user.id = :userId)) ORDER BY r.updatedAt DESC")
    List<CodingRoom> findAccessibleRooms(@Param("userId") Long userId);

    long countByIsActiveTrue();
}
