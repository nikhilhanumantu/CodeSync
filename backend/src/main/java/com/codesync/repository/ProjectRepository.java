package com.codesync.repository;

import com.codesync.model.Project;
import com.codesync.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;

@Repository
public interface ProjectRepository extends MongoRepository<Project, Long> {
    List<Project> findByOwnerAndIsArchivedFalseOrderByUpdatedAtDesc(User owner);
    List<Project> findByIsArchivedFalseAndIdInOrderByUpdatedAtDesc(Collection<Long> ids);
    long countByOwner(User owner);
}
