package com.kosign.bizweb_lms.org.service;

import com.kosign.bizweb_lms.org.dto.DepartmentRequest;
import com.kosign.bizweb_lms.common.exception.NotFoundExceptionClass;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.repository.DepartmentRepository;
import com.kosign.bizweb_lms.org.repository.OrganizationRepository;
import com.kosign.bizweb_lms.employee.repository.UserRepository;
import com.kosign.bizweb_lms.employee.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DepartmentService {
    private final DepartmentRepository departmentRepository;
    private final UserService userService;
    private final OrganizationRepository organizationRepository;




    private final UserRepository userRepository;

    /**
     * Departments are maintained in HRMS (the external emplinfo directory is no longer used).
     * HR creates, renames and removes them through the admin API.
     */
    @Transactional
    public Department createDepartment(DepartmentRequest request) {
        Organization organization = userService.getLoggedInUser().getOrganization();
        String name = required(request.getName(), "Department name");
        String code = isBlank(request.getDepartmentCode()) ? name.toUpperCase().replaceAll("\\s+", "_") : request.getDepartmentCode().trim();
        if (departmentRepository.existsByNameAndOrganization(name, organization)) {
            throw new IllegalArgumentException("A department named \"" + name + "\" already exists.");
        }
        if (departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(code, organization.getId()).isPresent()) {
            throw new IllegalArgumentException("Department code \"" + code + "\" is already used.");
        }
        Department department = new Department();
        department.setName(name);
        department.setDepartmentCode(code);
        department.setParentDepartmentCode(trimToNull(request.getParentDepartmentCode()));
        department.setOrganization(organization);
        return departmentRepository.save(department);
    }

    @Transactional
    public Department updateDepartment(Long id, DepartmentRequest request) {
        Department department = findInMyOrganization(id);
        if (!isBlank(request.getName()) && !request.getName().trim().equals(department.getName())) {
            String name = request.getName().trim();
            if (departmentRepository.existsByNameAndOrganization(name, department.getOrganization())) {
                throw new IllegalArgumentException("A department named \"" + name + "\" already exists.");
            }
            department.setName(name);
        }
        if (!isBlank(request.getDepartmentCode()) && !request.getDepartmentCode().trim().equals(department.getDepartmentCode())) {
            String code = request.getDepartmentCode().trim();
            if (departmentRepository.findFirstByDepartmentCodeAndOrganization_Id(code, department.getOrganization().getId()).isPresent()) {
                throw new IllegalArgumentException("Department code \"" + code + "\" is already used.");
            }
            department.setDepartmentCode(code);
        }
        if (request.getParentDepartmentCode() != null) {
            department.setParentDepartmentCode(trimToNull(request.getParentDepartmentCode()));
        }
        return departmentRepository.save(department);
    }

    /** Only empty departments can be deleted, so no employee loses their department. */
    @Transactional
    public void deleteDepartment(Long id) {
        Department department = findInMyOrganization(id);
        long members = userRepository.countByDepartment_Id(id);
        if (members > 0) {
            throw new IllegalArgumentException("Move the " + members + " employee(s) in \"" + department.getName() + "\" to another department first.");
        }
        departmentRepository.delete(department);
    }

    private Department findInMyOrganization(Long id) {
        Organization organization = userService.getLoggedInUser().getOrganization();
        Department department = departmentRepository.findById(id)
                .orElseThrow(() -> new NotFoundExceptionClass("Department not found: " + id));
        if (organization == null || department.getOrganization() == null
                || !organization.getId().equals(department.getOrganization().getId())) {
            throw new NotFoundExceptionClass("Department not found: " + id);
        }
        return department;
    }

    private static String required(String value, String label) {
        if (isBlank(value)) throw new IllegalArgumentException(label + " is required.");
        return value.trim();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static String trimToNull(String s) {
        return isBlank(s) ? null : s.trim();
    }

    public List<Department> getDepartmentsByOrganization() {
        User user= userService.getLoggedInUser();
        Organization organization= user.getOrganization();
        return departmentRepository.findByOrganization(organization);
    }

    public Optional<Department> getDepartmentByNameAndOrganization(String name, Organization organization) {
        return departmentRepository.findByNameAndOrganization(name, organization);
    }

    public List<Department> getDepartmentsByOrganizationId(String organizationId) {
        // The URL's organization ID is ignored: always the signed-in user's company (all of its departments).
        Organization organization = userService.getLoggedInUser().getOrganization();
        return organization == null ? List.of() : departmentRepository.findByOrganizationId(organization.getId());
    }

    public boolean departmentExistsInOrganization(String name, Organization organization) {
        return departmentRepository.existsByNameAndOrganization(name, organization);
    }

    public long countDepartmentsInOrganization(Organization organization) {
        return departmentRepository.countByOrganization(organization);
    }
}
