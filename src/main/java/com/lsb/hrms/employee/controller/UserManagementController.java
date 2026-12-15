package com.lsb.hrms.employee.controller;

import com.lsb.hrms.employee.model.Contract;
import com.lsb.hrms.employee.model.KosignUserDTO;

import com.google.api.gax.rpc.NotFoundException;
import com.lsb.hrms.employee.dto.UserDto;
import com.lsb.hrms.employee.model.Role;
import com.lsb.hrms.employee.model.User;
import com.lsb.hrms.employee.model.UserRole;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.employee.service.ContractService;
import com.lsb.hrms.org.service.DepartmentService;
import com.lsb.hrms.employee.service.UserService;
import com.lsb.hrms.employee.service.UserSyncService;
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
    private final com.lsb.hrms.employee.service.RoleService roleService;

    private final UserService userService;
    private final UserSyncService userSyncService;
    private final DepartmentService departmentService;
    private final ContractService contractService;
    private final com.lsb.hrms.employee.service.EmployeeService employeeService;

    @GetMapping("/users")
    @Operation(summary = "All active users of my company (HR admins)")
    public ResponseEntity<ApiResponse<List<UserDto>>> allUsers() {
        roleService.requireAnyPermission("employees.manage", "users.manage");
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


    @GetMapping("/get/all/user/role/{role}")
    @Operation(summary = "Get users by role", description = "Retrieves all users with a specific role")
    public ResponseEntity<ApiResponse<List<UserDto>>>getAllUserRole(@PathVariable("role") Role role){
        roleService.requireAnyPermission("employees.manage", "users.manage", "departments.manage", "workflows.manage");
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


    @PutMapping("/update/user/{loginIds}/role/{role}")
    @Operation(summary = "Update user role", description = "Updates the role(s) for a specific user")
    public ResponseEntity<ApiResponse<List<UserDto>>>updateRole(@PathVariable List<String> loginIds, @PathVariable Set<Role> role){
        roleService.requireCanSetBaseRoles(loginIds, role);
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
        roleService.requireAnyPermission("employees.manage", "users.manage", "roles.manage");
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

    @GetMapping({"/getAllContract", "/contracts"}) // the second is the new name; the first stays for old apps
    @Operation(summary = "Get all contracts", description = "Retrieves all contracts in the system")
    public ResponseEntity<ApiResponse<List<Contract>>> getAllContracts() {
        roleService.requireAnyPermission("employees.manage", "users.manage");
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

}
