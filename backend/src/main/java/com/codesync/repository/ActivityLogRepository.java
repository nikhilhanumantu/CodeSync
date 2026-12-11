package com.codesync.repository;

import com.codesync.model.ActivityLog;
import com.codesync.model.Project;
import com.codesync.model.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;

@Repository
public interface ActivityLogRepository extends MongoRepository<ActivityLog, Long> {
    List<ActivityLog> findByProjectOrderByCreatedAtDesc(Project project, Pageable pageable);
    List<ActivityLog> findByProject(Project project);
    List<ActivityLog> findByProjectInOrUserOrderByCreatedAtDesc(Collection<Project> projects, User user, Pageable pageable);
    List<ActivityLog> findByUserOrderByCreatedAtDesc(User user, Pageable pageable);
    List<ActivityLog> findTop20ByOrderByCreatedAtDesc();
}
