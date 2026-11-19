package com.lab.school.repository;

import com.lab.school.entity.enums.UserRole;
import org.springframework.data.jpa.repository.EntityGraph;
import java.util.Optional;

import com.lab.school.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByUsername(String username);

    @EntityGraph(attributePaths = "roles")
    Optional<User> findByUsername(String username);

    boolean existsByRole(UserRole role);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);
}
