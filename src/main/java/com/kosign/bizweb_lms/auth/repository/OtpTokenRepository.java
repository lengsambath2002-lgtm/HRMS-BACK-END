package com.kosign.bizweb_lms.auth.repository;

import com.kosign.bizweb_lms.auth.model.OtpToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface OtpTokenRepository extends JpaRepository<OtpToken, Long> {

    Optional<OtpToken> findTopByUserIdAndOrgIdAndUsedFalseOrderByCreatedAtDesc(String userId, String orgId);

    Optional<OtpToken> findTopByUserIdAndOrgIdOrderByCreatedAtDesc(String userId, String orgId);

    @Modifying
    @Query("update OtpToken o set o.used = true where o.userId = :userId and o.orgId = :orgId and o.used = false")
    int invalidateAll(@Param("userId") String userId, @Param("orgId") String orgId);

    @Modifying
    @Query("delete from OtpToken o where o.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") LocalDateTime before);
}
