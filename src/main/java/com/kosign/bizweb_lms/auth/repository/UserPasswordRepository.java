package com.kosign.bizweb_lms.auth.repository;

import com.kosign.bizweb_lms.auth.model.UserPassword;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserPasswordRepository extends JpaRepository<UserPassword, Long> {
    Optional<UserPassword> findTopByUserIdOrderByCreatedAtDesc(Long userId);
}
