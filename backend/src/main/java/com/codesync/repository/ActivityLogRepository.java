package com.codesync.repository;

import com.codesync.model.ActivityLog;
import com.codesync.model.Project;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findByProjectOrderByCreatedAtDesc(Project project, Pageable pageable);
    List<ActivityLog> findByProject(Project project);
    List<ActivityLog> findTop20ByOrderByCreatedAtDesc();
}
