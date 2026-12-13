package com.kosign.bizweb_lms.employee.controller;

import com.kosign.bizweb_lms.employee.model.Contract;
import com.kosign.bizweb_lms.employee.model.KosignUserDTO;

import com.google.api.gax.rpc.NotFoundException;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.model.Role;
import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.employee.model.UserRole;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.ContractService;
import com.kosign.bizweb_lms.org.service.DepartmentService;
import com.kosign.bizweb_lms.employee.service.UserService;
import com.kosign.bizweb_lms.employee.service.UserSyncService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/admin/user_management")
@RequiredArgsConstructor
public class UserManagementController {

    private final UserService userService;
    private final UserSyncService userSyncService;
    private final DepartmentService departmentService;
    private final ContractService contractService;
    private final com.kosign.bizweb_lms.employee.service.EmployeeService employeeService;

    @GetMapping("/users")
    @Operation(summary = "All active users of my company (HR admins)")
    public ResponseEntity<ApiResponse<List<UserDto>>> allUsers() {
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "Get All Users successfully",
                userService.getAllUser(null), LocalDateTime.now()));
    }

    @PutMapping("/users/{loginId}/remove")
    @Operation(summary = "Remove a user (HR admins)",
            description = "Deactivates the employee, takes them off check-in and removes their devices. Refuses yourself and the last HR admin.")
    public ResponseEntity<ApiResponse<String>> removeUser(@PathVariable String loginId) {
        employeeService.removeByLoginId(loginId);
        return ResponseEntity.ok(new ApiResponse<>(true, HttpStatus.OK.value(), "removed user successfully.", null, LocalDateTime.now()));
    }

    @PostMapping("/sync")
    @Operation(summary = "Sync users", description = "Creates a login account (no password yet) for every employee that has none. Employee data is maintained in HRMS; there is no external directory to pull from.")
    public ResponseEntity<String> syncUsers() {
        int created = userSyncService.syncLocalAccounts();
        return ResponseEntity.ok("User sync completed. " + created + " new login account(s) created.");
    }

    @GetMapping("/userRoles/{loginId}/{organizationId}")
   @Operation(summary = "Get user roles", description = "Retrieves user roles for a specific user in an organization")
   public ResponseEntity<ApiResponse<UserRole>>getAllUserRole(@PathVariable("loginId") String loginId, @PathVariable("organizationId")String organizationId){
        try {
            UserRole userRole = userService.getUserRoleInMyCompany(loginId, organizationId);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get User role  successfully",
                    userRole,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get User role: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }


    @GetMapping("/get/all/user/role/{role}")
    @Operation(summary = "Get users by role", description = "Retrieves all users with a specific role")
    public ResponseEntity<ApiResponse<List<UserDto>>>getAllUserRole(@PathVariable("role") Role role){
        try {
            List<UserDto> userDtos = userService.getAllUserHasRole(role);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all User by role  successfully",
                    userDtos,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get all User by role: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PutMapping("update/available_checking/{userId}/{availableChecking}")
    @Operation(summary = "Update available checking", description = "Updates the available checking setting for a user")
    public ResponseEntity<ApiResponse<User>> updateAvailableChecking(@PathVariable("userId") Long userId, @PathVariable("availableChecking") String availableChecking){
        try {
            User user = userService.updateAvailableChecking(userId, availableChecking);
            return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Update available checking successfully",
                user,
                LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (IllegalArgumentException e) {
            return new ResponseEntity<>(new ApiResponse<>(
                false,
                HttpStatus.BAD_REQUEST.value(),
                "Invalid input: " + e.getMessage(),
                null,
                LocalDateTime.now()
            ), HttpStatus.BAD_REQUEST);
        } catch (NotFoundException e) {
            return new ResponseEntity<>(new ApiResponse<>(
                false,
                HttpStatus.NOT_FOUND.value(),
                "User not found: " + e.getMessage(),
                null,
                LocalDateTime.now()
            ), HttpStatus.NOT_FOUND);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "Fail to update available checking: " + e.getMessage(),
                null,
                LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/organization")
    @Operation(summary = "Get users by organization", description = "Retrieves paginated list of users in the organization")
    public ResponseEntity<ApiResponse<Page<UserDto>>> getUsersByOrganization(
            Pageable pageable) {
        try {
            Page<UserDto> users = userService.getUsersByOrganization(pageable);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get User by organization successfully",
                    users,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get User by organization: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }

    }

    @PostMapping("/assign-default-work-hour/{hourSetId}")
    @Operation(summary = "Assign default work hour to all users", description = "Assigns a default work hour set to all users in the system")
    public ResponseEntity<ApiResponse<String>> assignDefaultWorkHourToAllUsers(@PathVariable Long hourSetId) {
        try {
            userService.assignDefaultWorkHourToAllUsers(hourSetId);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Default work hour assigned to all users successfully",
                    null,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to assigned to all users: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }


    @GetMapping("/department/{department_id}")
    @Operation(summary = "Get users by department", description = "Retrieves paginated list of users in a specific department")
    public ResponseEntity<ApiResponse<Page<UserDto>>> getUsersByDepartment(
            @PathVariable("department_id") Long departmentId,
            Pageable pageable) {
        try{
            Page<UserDto> users = userService.getUsersByDepartment(departmentId, pageable);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get users by department successfully",
                    users,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get users by department: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PutMapping("/update/user/{loginIds}/role/{role}")
    @Operation(summary = "Update user role", description = "Updates the role(s) for a specific user")
    public ResponseEntity<ApiResponse<List<UserDto>>>updateRole(@PathVariable List<String> loginIds, @PathVariable Set<Role> role){
        List<UserDto> updateRole= userService.updateRole(loginIds,role);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Update User Role Successfully",
                updateRole,
                LocalDateTime.now()
        ),HttpStatus.OK);
    }

    @GetMapping("/get/roles")
    @Operation(summary = "Get all roles", description = "Retrieves all unique roles available in the system")
    public ResponseEntity<ApiResponse<List<Role>>> getRoles(){
        try{
            List<Role> roles = userService.getAllUniqueRoles(); // Corrected type

            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get roles successfully",
                    roles,
                    LocalDateTime.now()
            ), HttpStatus.OK);

        }catch (Exception e){
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to get roles" + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ),HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

//    @PutMapping("/assign-manger/{userId}")
//    public ResponseEntity<ApiResponse<User>> assignManagerToUser(@PathVariable("userId") Long userId,@RequestBody List<Long> managerIds) {
//        try {
//            User updatedUser = userService.assignManagers(userId, managerIds);
//            return new ResponseEntity<>(new ApiResponse<>(
//                    true,
//                    "Manager assigned to users successfully",
//                    updatedUser,
//                    LocalDateTime.now()
//            ), HttpStatus.OK);
//        } catch (Exception e) {
//            return new ResponseEntity<>(new ApiResponse<>(
//                    false,
//                    "Fail to assigned Manager to users : " + e.getMessage(),
//                    null,
//                    LocalDateTime.now()
//            ), HttpStatus.INTERNAL_SERVER_ERROR);
//        }
//    }

    @GetMapping("/getAllContract")
    @Operation(summary = "Get all contracts", description = "Retrieves all contracts in the system")
    public ResponseEntity<ApiResponse<List<Contract>>> getAllContracts() {
        try{
            List<Contract> contracts = contractService.getAllContracts();
            return new ResponseEntity<>( new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all contract successfully!",
                    contracts,
                    LocalDateTime.now()
            ), HttpStatus.OK);

        }catch (Exception e){
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping("/insert_user")
    @Operation(summary = "Insert approved user", description = "Creates (or re-activates) an employee in the signed-in HR admin's company when HR approves a sign-up request")
    public ResponseEntity<ApiResponse<User>> insertUserApproved(@RequestBody KosignUserDTO kosignUserDTO) throws Exception {
        User user = userService.insertUserApproved(kosignUserDTO);
        return ResponseEntity.ok(
                new ApiResponse<>(
                        true,
                        HttpStatus.OK.value(),
                        "Insert user approved successfully",
                        user,
                        LocalDateTime.now()
                )
        );
    }
}
