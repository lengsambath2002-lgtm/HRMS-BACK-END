package com.lsb.hrms.auth.repository;

import com.lsb.hrms.auth.model.UserPassword;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserPasswordRepository extends JpaRepository<UserPassword, Long> {
    Optional<UserPassword> findTopByUserIdOrderByCreatedAtDesc(Long userId);
}
