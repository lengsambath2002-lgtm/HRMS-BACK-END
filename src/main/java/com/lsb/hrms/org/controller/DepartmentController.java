package com.lsb.hrms.org.controller;

import com.lsb.hrms.org.dto.DepartmentRequest;
import com.lsb.hrms.org.model.Department;
import com.lsb.hrms.org.model.Organization;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.org.service.DepartmentService;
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
    private final com.lsb.hrms.common.tenant.CurrentCompany currentCompany;

    @GetMapping("/organization/{organizationId}")
    @Operation(summary = "Get departments by organization", description = "Retrieves all departments belonging to a specific organization")
    public ResponseEntity<ApiResponse<List<Department>>> getDepartmentsByOrganizationId(@PathVariable String organizationId) {
        // Kept for old callers. The company always comes from the sign-in; another company's ID is not found.
        if (!"mine".equalsIgnoreCase(organizationId) && !organizationId.equals(currentCompany.id())) {
            throw new com.lsb.hrms.common.exception.AuthException(HttpStatus.NOT_FOUND, "Company not found.");
        }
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
