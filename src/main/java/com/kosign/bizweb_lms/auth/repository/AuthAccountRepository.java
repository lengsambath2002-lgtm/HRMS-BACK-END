package com.kosign.bizweb_lms.auth.repository;

import com.kosign.bizweb_lms.auth.model.AuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AuthAccountRepository extends JpaRepository<AuthAccount, Long> {

    Optional<AuthAccount> findByUserIdAndOrgId(String userId, String orgId);

    List<AuthAccount> findByUserIdIgnoreCase(String userId);

    List<AuthAccount> findByEmailIgnoreCase(String email);

    List<AuthAccount> findByPlatformAdminTrue();

    List<AuthAccount> findByOrgId(String orgId);

    List<AuthAccount> findByEmailIgnoreCaseAndOrgId(String email, String orgId);

    boolean existsByEmailIgnoreCaseAndOrgIdAndRequestStatusNot(String email, String orgId, String requestStatus);

    List<AuthAccount> findByOrgIdOrderByCreatedAtDesc(String orgId);

    List<AuthAccount> findByOrgIdAndLockedTrue(String orgId);

    long countByOrgIdAndLockedTrue(String orgId);

    long countByOrgIdAndRequestStatus(String orgId, String requestStatus);
}
