package com.codesync.repository;

import com.codesync.model.FileVersion;
import com.codesync.model.ProjectFile;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface FileVersionRepository extends MongoRepository<FileVersion, Long> {
    List<FileVersion> findByFileOrderByVersionNumberDesc(ProjectFile file);
    Optional<FileVersion> findByFileAndVersionNumber(ProjectFile file, Integer versionNumber);
    Optional<FileVersion> findFirstByFileOrderByVersionNumberDesc(ProjectFile file);
    void deleteByFile(ProjectFile file);
}
