package com.codesync.repository;

import com.codesync.model.Project;
import com.codesync.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {
    List<Project> findByOwnerAndIsArchivedFalseOrderByUpdatedAtDesc(User owner);
    
    @Query("SELECT p FROM Project p WHERE p.isArchived = false AND (p.owner.id = :userId OR EXISTS (SELECT pm FROM ProjectMember pm WHERE pm.project = p AND pm.user.id = :userId)) ORDER BY p.updatedAt DESC")
    List<Project> findAccessibleProjects(@Param("userId") Long userId);

    @Query("SELECT p FROM Project p WHERE p.isArchived = false AND EXISTS (SELECT pm FROM ProjectMember pm WHERE pm.project = p AND pm.user.id = :userId AND p.owner.id != :userId) ORDER BY p.updatedAt DESC")
    List<Project> findSharedWithMeProjects(@Param("userId") Long userId);

    long countByOwner(User owner);
}
