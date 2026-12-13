package com.kosign.bizweb_lms.employee.repository;

import com.kosign.bizweb_lms.employee.model.ManageUser;
import com.kosign.bizweb_lms.employee.model.User;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.*;
@Repository
public interface ManageUseRepository extends JpaRepository<ManageUser,Long> {

    @Query("SELECT m FROM ManageUser m WHERE m.user.loginId = :loginId")
    List<ManageUser> findByLoginId(String loginId);

    @Query("SELECT m FROM ManageUser m WHERE m.user.loginId = :loginId")
    List<ManageUser> findByManagerId(List<String> loginId);

    @Query("SELECT mu FROM ManageUser mu WHERE mu.user = :user AND mu.enabled = true AND mu.id IN " +
        "(SELECT MIN(mu2.id) FROM ManageUser mu2 WHERE mu2.user = :user AND mu2.enabled = true GROUP BY mu2.manager.id)")
    List<ManageUser> findByUserAndManagerEnabled(@Param("user") User user);

//    @Query("SELECT mu FROM ManageUser mu WHERE mu.user.loginId = :loginId AND mu.manager.loginId = :managerId")
//    ManageUser findByLoginIdAndManagerId(@Param("loginId") String loginId, @Param("managerId") String managerId);
@Query("SELECT mu FROM ManageUser mu WHERE mu.user.loginId = :loginId " +
        "AND mu.manager.loginId = :managerId AND mu.enabled = true")
List<ManageUser> findByLoginIdAndManagerId(@Param("loginId") String loginId,
                                             @Param("managerId") String managerId);

    @Query("SELECT mu FROM ManageUser mu WHERE mu.user.id = :userId AND mu.manager.id = :managerId AND mu.enabled = true ")
    ManageUser findByUserIdAndManagerId(@Param("userId") Long userId, @Param("managerId") Long managerId);

    @Query("""
       SELECT mu
       FROM ManageUser mu
       WHERE mu.user.id = :userId 
         AND mu.manager.id = :managerId 
         AND mu.enabled = true
       """)
    Optional<ManageUser> findByUserIdAndManagerIdAndEnabledTrue(
            @Param("userId") Long userId,
            @Param("managerId") Long managerId
    );


    @Modifying
    @Transactional
    @Query("DELETE FROM ManageUser um WHERE um.user.loginId = :loginId")
    void deleteByLoginId(String loginId);

    @Query("SELECT mu FROM ManageUser mu WHERE mu.user.id = :userId AND mu.enabled = true")
    List<ManageUser> findByUserId(Long userId);

    @Query("SELECT mu FROM ManageUser mu WHERE mu.user.id IN :userIds AND mu.enabled = true")
    List<ManageUser> findByUserIdIn(@Param("userIds") Collection<Long> userIds);

    @Query("SELECT mu FROM ManageUser mu WHERE mu.user.id = :userId")
    List<ManageUser> findAllByUserId(@Param("userId") Long userId);

    @Query("SELECT m.manager.id FROM ManageUser m WHERE m.user.id = :userId AND m.enabled = true")
    List<Long> findManagerIdsByUserId(@Param("userId") Long userId);

    @Query("""
            SELECT DISTINCT mu.manager FROM ManageUser mu
                    WHERE mu.enabled = true""")
    List<User> findAllManagers();

    @Query(value = """
    SELECT
        mu.user_id,
        mu.manager_id,
        u.name,
        u.login_id
    FROM user_manager mu
    JOIN users u ON u.id = mu.manager_id
    WHERE mu.enabled = true
""", nativeQuery = true)
    List<Object[]> findAllManagerRelations();

    List<ManageUser> findByUserAndEnabledTrueOrderByManagerLevelAsc(User user);

    Optional<ManageUser> findByUserAndManagerAndEnabledTrue(User user, User manager);

    Optional<ManageUser> findByUserAndManagerLevelAndEnabledTrue(User user, Integer level);

    @Query("""
SELECT
    um.user.id,
    um.manager.id,
    um.manager.name,
    um.manager.loginId,
    um.managerLevel
FROM ManageUser um
WHERE um.user.id = :userId
AND um.enabled = true
ORDER BY um.managerLevel ASC
""")
    List<Object[]> findManagersByUser(@Param("userId") Long userId);

    // ---- Company-scoped lookups (multi-company isolation) ----

    @Query("SELECT m FROM ManageUser m WHERE m.user.organization.id = :orgId")
    List<ManageUser> findAllByUserOrganizationId(@Param("orgId") String orgId);

    @Query("""
            SELECT DISTINCT mu.manager FROM ManageUser mu
                    WHERE mu.enabled = true AND mu.manager.organization.id = :orgId""")
    List<User> findAllManagersByOrganization(@Param("orgId") String orgId);
}
