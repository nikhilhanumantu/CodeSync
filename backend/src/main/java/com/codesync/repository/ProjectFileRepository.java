package com.codesync.repository;

import com.codesync.model.Project;
import com.codesync.model.ProjectFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectFileRepository extends JpaRepository<ProjectFile, Long> {
    List<ProjectFile> findByProjectOrderByIsDirectoryDescPathAsc(Project project);
    List<ProjectFile> findByProject(Project project);
    Optional<ProjectFile> findByProjectAndPath(Project project, String path);
    boolean existsByProjectAndPath(Project project, String path);
    void deleteByProjectAndPath(Project project, String path);
    void deleteByProject(Project project);
}
