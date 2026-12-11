package com.codesync.repository;

import com.codesync.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends MongoRepository<User, Long> {
    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    List<User> findTop20ByUsernameContainingIgnoreCaseOrFullNameContainingIgnoreCase(String username, String fullName);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
}
