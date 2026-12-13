package com.kosign.bizweb_lms.org.controller;

import com.kosign.bizweb_lms.org.dto.DepartmentRequest;
import com.kosign.bizweb_lms.org.model.Department;
import com.kosign.bizweb_lms.org.model.Organization;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.org.service.DepartmentService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/admin/department")
@RequiredArgsConstructor
public class DepartmentController {
    private final DepartmentService departmentService;
    private final com.kosign.bizweb_lms.common.tenant.CurrentCompany currentCompany;

    @GetMapping("/organization/{organizationId}")
    @Operation(summary = "Get departments by organization", description = "Retrieves all departments belonging to a specific organization")
    public ResponseEntity<ApiResponse<List<Department>>> getDepartmentsByOrganizationId(@PathVariable String organizationId) {
        try {
            List<Department> department = departmentService.getDepartmentsByOrganizationId(organizationId);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get department by organization  successfully",
                    department,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get department by organization: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/organization/findAllDepartment")
    @Operation(summary = "Get all departments in organization", description = "Retrieves all departments in the current user's organization")
    public ResponseEntity<ApiResponse<List<Department>>> getAllDepartementInOrganization() {

        try {
            List<Department> department = departmentService.getDepartmentsByOrganization();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all  department  successfully",
                    department,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get all  department : " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/check")
    @Operation(summary = "Check department existence", description = "Checks if a department with the given name exists in the specified organization")
    public ResponseEntity<ApiResponse<Boolean>> checkDepartmentExists(
            @RequestParam String name,
            @RequestParam(required = false) String organizationId) {
        try {
            // Always the signed-in user's company; organizationId is ignored (kept for older clients)
            Organization organization = new Organization();
            organization.setId(currentCompany.id());

            boolean exists = departmentService.departmentExistsInOrganization(name, organization);

            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Department existence check completed successfully",
                    exists,
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to check department existence: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }


    @GetMapping({"/count", "/count/{organizationId}"})
    @Operation(summary = "Count departments in organization", description = "Returns the total count of departments in a specific organization")
    public ResponseEntity<ApiResponse<Long>> countDepartmentsInOrganization(@PathVariable(required = false) String organizationId) {
        try {
            // Always the signed-in user's company; the path value is ignored (kept for older clients)
            Organization organization = new Organization();
            organization.setId(currentCompany.id());

            long count = departmentService.countDepartmentsInOrganization(organization);

            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Department count retrieved successfully",
                    count,
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to retrieve department count: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

    @PostMapping
    @Operation(summary = "Create department", description = "Creates a department in the HR admin's organization")
    public ResponseEntity<ApiResponse<Department>> createDepartment(@RequestBody DepartmentRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Department created successfully",
                departmentService.createDepartment(request), LocalDateTime.now()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update department", description = "Renames a department or changes its code / parent")
    public ResponseEntity<ApiResponse<Department>> updateDepartment(@PathVariable Long id, @RequestBody DepartmentRequest request) {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Department updated successfully",
                departmentService.updateDepartment(id, request), LocalDateTime.now()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete department", description = "Deletes an empty department")
    public ResponseEntity<ApiResponse<Void>> deleteDepartment(@PathVariable Long id) {
        departmentService.deleteDepartment(id);
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Department deleted successfully",
                null, LocalDateTime.now()));
    }

}
