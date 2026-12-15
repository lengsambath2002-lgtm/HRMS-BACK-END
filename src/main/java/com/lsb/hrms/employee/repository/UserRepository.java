package com.lsb.hrms.employee.repository;

import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.employee.model.Role;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByLoginId(String loginId);

    long countByDepartment_Id(Long departmentId);

    /** Active employees per unit of one company: rows of [department id, count]. */
    @Query("select u.department.id, count(u) from User u where u.organization.id = :orgId and u.department is not null"
            + " and (u.activeStatus is null or u.activeStatus <> 'N') group by u.department.id")
    List<Object[]> countActiveByDepartment(@Param("orgId") String orgId);

    /** Active employees of one company (not removed or turned off). */
    @Query("select count(u) from User u where u.organization.id = :orgId and (u.activeStatus is null or u.activeStatus <> 'N')")
    long countActiveByOrganization(@Param("orgId") String orgId);

    long countByOrganization_Id(String organizationId);

    java.util.List<User> findByOrganization_IdOrderByIdDesc(String organizationId);

    boolean existsByLoginIdIgnoreCase(String loginId);
    Optional<User> findByInternalId(String internalId);
    Optional<User> findByLoginIdAndOrganization_Id(String loginId, String organizationId);

    Optional<User> findByOrganizationIdAndId(String organizationId, Long id);

    Optional<User> findByLoginIdAndOrganization(String loginId, Organization organization);

    User getUserByLoginId(String loginId);

    List<User> findAllByLoginIdIn(List<String> loginIds);

    @Query("SELECT u.id FROM User u WHERE u.organization.id = :organizationId")
    List<Long> findEmployeeIdsByOrganization(@Param("organizationId") String organizationId);

    @Query("SELECT u FROM User u WHERE u.department.name IN :departmentNames")
    List<User>findByDepartmentNameIn(@Param("departmentNames") List<String> departmentNames);

    @Query("SELECT u FROM User u JOIN ManageUser m ON u.id = m.user.id WHERE m.manager.id = :managerId")
    List<User> findUserByManagerId(@Param("managerId") Long managerId);

    List<User> findAllByRoles(Role role);

    @Query("SELECT DISTINCT r FROM User u JOIN u.roles r")
    List<Role> findAllUniqueRoles();

    @Modifying
    @Transactional
    @Query("UPDATE User u SET u.organization = NULL WHERE u.id = :userId")
    void clearOrganizationBeforeUpdate(@Param("userId") Long userId);

    User findUserById(Long id);

    @Query(value = """
    SELECT DISTINCT u.login_id
    FROM users u
             JOIN user_manager um ON u.id = um.manager_id
             JOIN user_roles ur ON um.manager_id = ur.user_id
             JOIN department d ON u.department_id = d.id
    WHERE ur.role IN ('MANAGER_ADMIN', 'HR_ADMIN')
      AND d.name = :departmentName
""", nativeQuery = true)
    String findHrIdOrManagerIdByDepartmentName(String departmentName);


    @Query(value = """
    SELECT DISTINCT u.login_id
    From user_manager um
             JOIN users u ON um.manager_id = u.id
             JOIN department d ON u.department_id = d.id
    where um.manager_id= :id""",nativeQuery = true)
    String findMangerId(Long id);

    @Query(value = """
    SELECT DISTINCT u.login_id
    FROM users u
             JOIN user_roles ur ON u.id = ur.user_id
             JOIN department d ON u.department_id = d.id
    WHERE ur.role = 'HR_ADMIN'
    AND d.name = :departmentName
    LIMIT 1""",nativeQuery = true)
    String findCeoIdOrHrId(String departmentName);


    @Modifying
    @Transactional
    // Only an hour set of the employee's own company (every company has its own seting_hours rows)
    @Query(value = " UPDATE users\n" +
            " SET default_work_hour_set_id = ( select h.id from seting_hours h where h.start_work_time=:startTime and h.end_work_time=:endTime" +
            "   and h.org_id = (select u.organization_id from users u where u.id = :userId) order by h.id limit 1" +
            " )\n" +
            " WHERE users.id =:userId",nativeQuery = true)
    void updateWorkHour(Long userId,String startTime,String endTime);


    @Query("""
    SELECT u
    FROM User u
    JOIN u.department d
    WHERE u.activeStatus = 'Y'
        ORDER BY (CASE WHEN u.updatedBy IS NULL THEN 0 ELSE 1 END) ASC,
        d.name ASC,
        u.updatedAt DESC
    """)
    List<User> findAllUser();

    List<User> findByOrganization(Organization organization);

    @Query("""
    SELECT u
    FROM User u
    JOIN u.department d
    WHERE u.organization.id = :organizationId and u.activeStatus = 'Y'
        ORDER BY (CASE WHEN u.updatedBy IS NULL THEN 0 ELSE 1 END) ASC,
        d.name ASC,
        u.updatedAt DESC
    """)
    List<User> findByOrganization_Id(String organizationId);

    /** Same as findByOrganization_Id but with LEFT JOIN department so users without department are included. */
    @Query("""
    SELECT u
    FROM User u
    LEFT JOIN u.department d
    WHERE u.organization.id = :organizationId AND u.activeStatus = 'Y'
    ORDER BY (CASE WHEN u.updatedBy IS NULL THEN 0 ELSE 1 END) ASC,
        d.name ASC NULLS LAST,
        u.updatedAt DESC
    """)
    List<User> findByOrganizationIdAndActiveStatus(String organizationId);

    @Query("SELECT DISTINCT u.position FROM User u WHERE u.position IS NOT NULL AND u.position != '' ORDER BY u.position ASC")
    List<String> findAllPositions();

    // ---- Company-scoped lookups (multi-company isolation) ----

    List<User> findAllByLoginIdInAndOrganization_Id(List<String> loginIds, String organizationId);

    List<User> findAllByRolesAndOrganization_Id(Role role, String organizationId);

    @Query("SELECT DISTINCT r FROM User u JOIN u.roles r WHERE u.organization.id = :organizationId")
    List<Role> findAllUniqueRolesByOrganization(@Param("organizationId") String organizationId);

    @Query("SELECT DISTINCT u.position FROM User u WHERE u.organization.id = :organizationId AND u.position IS NOT NULL AND u.position != '' ORDER BY u.position ASC")
    List<String> findAllPositionsByOrganization(@Param("organizationId") String organizationId);

    @Query(value = """
    SELECT DISTINCT u.login_id
    FROM users u
             JOIN user_roles ur ON u.id = ur.user_id
             JOIN department d ON u.department_id = d.id
    WHERE ur.role = 'HR_ADMIN'
    AND d.name = :departmentName
    AND u.organization_id = :orgId
    LIMIT 1""", nativeQuery = true)
    String findCeoIdOrHrIdInOrganization(@Param("departmentName") String departmentName, @Param("orgId") String orgId);
}

