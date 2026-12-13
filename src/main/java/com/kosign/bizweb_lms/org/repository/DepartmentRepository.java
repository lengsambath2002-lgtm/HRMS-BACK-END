package com.kosign.bizweb_lms.org.repository;

import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DepartmentRepository extends JpaRepository<Department, Long> {

    /** All units of a company (any type), in tree order hints. */
    List<Department> findByOrganization_IdOrderBySortOrderAscNameAsc(String organizationId);

    Optional<Department> findByIdAndOrganization_Id(Long id, String organizationId);

    long countByParent_Id(Long parentId);
    Optional<Department> findByDepartmentCode(String code);

    Optional<Department> findFirstByDepartmentCodeAndOrganization_Id(String code, String organizationId);
    @Query(value = "SELECT id from department where name =:code",nativeQuery = true)
    Optional<Department> findByDepartmentCodeSync(String code);



    Optional<Department> findByName(String name);


    @Query(value = """
   SELECT * from department
   where organization_id = :#{#organization.id}
     and id in (select department_id from users where active_status='Y' group by department_id)
""",nativeQuery = true)
    List<Department> findByOrganization(Organization organization);

    Optional<Department> findByNameAndOrganization(String name, Organization organization);

    List<Department> findByOrganizationId(String organizationId);

    boolean existsByNameAndOrganization(String name, Organization organization);

    long countByOrganization(Organization organization);
//    List<Department> findByManagerId(String managerId);

}
