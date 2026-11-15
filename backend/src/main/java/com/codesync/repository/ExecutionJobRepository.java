package com.codesync.repository;

import com.codesync.model.ExecutionJob;
import com.codesync.model.Project;
import com.codesync.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface ExecutionJobRepository extends JpaRepository<ExecutionJob, Long> {
    List<ExecutionJob> findByProjectOrderByCreatedAtDesc(Project project);
    List<ExecutionJob> findByUserOrderByCreatedAtDesc(User user);
    void deleteByProject(Project project);
    long countByStatus(String status);
}
