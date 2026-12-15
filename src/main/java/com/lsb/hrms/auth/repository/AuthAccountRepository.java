package com.lsb.hrms.auth.repository;

import com.lsb.hrms.auth.model.AuthAccount;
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

    /** People who signed in since the given time (platform overview). */
    long countByLastLoginAtGreaterThanEqual(java.time.LocalDateTime since);

    long countByOrgIdAndLastLoginAtGreaterThanEqual(String orgId, java.time.LocalDateTime since);

    /** The company's most recent sign-in, as "last activity". */
    Optional<AuthAccount> findFirstByOrgIdAndLastLoginAtNotNullOrderByLastLoginAtDesc(String orgId);
}
