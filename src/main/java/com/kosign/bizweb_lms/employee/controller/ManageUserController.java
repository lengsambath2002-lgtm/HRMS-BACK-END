package com.kosign.bizweb_lms.employee.controller;


import com.kosign.bizweb_lms.employee.dto.ManagerUserDto;
import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.employee.model.ManageUser;

import com.kosign.bizweb_lms.employee.model.User;
import com.kosign.bizweb_lms.org.model.AssignManagerLevelRequest;
import com.kosign.bizweb_lms.device.model.MultiDevice;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.ManageUserSevice;
import com.kosign.bizweb_lms.employee.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("admin/manage-user")
@RequiredArgsConstructor
public class ManageUserController {

    private final ManageUserSevice manageUserSevice;
    private final UserService userService;

    @PostMapping("/{loginId}/assign-managers")
    @Operation(summary = "Assign managers to user", description = "Assigns one or more managers to a user by login ID")
    public ResponseEntity<ApiResponse<List<ManagerUserDto>>> assignManagers(
            @PathVariable List<String> loginId,
            @RequestBody(required = false) List<AssignManagerLevelRequest> requests) throws Exception{
        // Filter out invalid/default requests
        List<AssignManagerLevelRequest> validRequests = filterValidRequests(requests);
        List<ManagerUserDto> assignments = manageUserSevice.assignManagers(loginId, validRequests);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Manager assignment completed successfully",
                assignments,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PutMapping("/{loginId}/assign-managers")
    @Operation(summary = "Update manager assignments", description = "Updates the manager assignments for a user by login ID")
    public ResponseEntity<ApiResponse<List<ManagerUserDto>>> updateAssignManagers(
            @PathVariable List<String> loginId,
            @RequestBody(required = false) List<AssignManagerLevelRequest> requests) throws Exception {
            // Filter out invalid/default requests
            List<AssignManagerLevelRequest> validRequests = filterValidRequests(requests);
            List<ManagerUserDto> managerUserDto = manageUserSevice.updateAssignManagers(loginId, validRequests);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Update assign manager to user successfully",
                    managerUserDto,
                    LocalDateTime.now()
            ), HttpStatus.OK);

    }

    /**
     * Filters out invalid or default request values
     * Removes requests where:
     * - managerLoginId is null, empty, or equals "string" (default placeholder)
     * - level is null or equals 0 (default/invalid value)
     */
    private List<AssignManagerLevelRequest> filterValidRequests(List<AssignManagerLevelRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return null;
        }
        
        List<AssignManagerLevelRequest> validRequests = requests.stream()
                .filter(req -> req != null)
                .filter(req -> {
                    String managerLoginId = req.getManagerLoginId();
                    Integer level = req.getLevel();
                    
                    // Check if managerLoginId is valid (not null, not empty, not "string")
                    boolean isValidManagerId = managerLoginId != null 
                            && !managerLoginId.trim().isEmpty() 
                            && !managerLoginId.equals("string");
                    
                    // Check if level is valid (not null, not 0)
                    boolean isValidLevel = level != null && level > 0;
                    
                    return isValidManagerId && isValidLevel;
                })
                .collect(Collectors.toList());
        
        // Return null if all requests were invalid (empty list), so service treats it as "disable all"
        return validRequests.isEmpty() ? null : validRequests;
    }

    @GetMapping("/findAlluserManager")
    @Operation(summary = "Get all user-manager assignments", description = "Retrieves all user-manager assignment relationships")
    public ResponseEntity<ApiResponse<List<ManageUser>>> getAllUserManagerAssign() {
        try {

            List<ManageUser> manageUsers = manageUserSevice.findAllUserManager();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get All list manager assign to user  successfully",
                    manageUsers,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get All list manager assign to user: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/{loginId}/managers")
    @Operation(summary = "Get user with managers", description = "Retrieves a user and their assigned managers by login ID")
    public ResponseEntity<ApiResponse<List<ManagerUserDto>>> getUserWithManagers(@PathVariable List<String> loginId) throws Exception {

        List<ManagerUserDto> userWithManagers = manageUserSevice.getUserWithManagersDto(loginId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get managerUser by loginid successfully",
                userWithManagers,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/getAllManager")
    @Operation(summary = "Get all managers", description = "Retrieves all users with manager role")
    public ResponseEntity<ApiResponse<List<User>>> getAllManager() {
        try {

            List<User> manageUsers = manageUserSevice.findAllManagers();
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Get all list manager successfully",
                    manageUsers,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Get All list manager: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PutMapping("/multi_device/{userId}/{multiDevice}")
    @Operation(summary = "Update multi-device setting", description = "Updates the multi-device permission setting for a user")
    public ResponseEntity<ApiResponse<UserDto>> updateMultiDevice(
            @PathVariable Long userId,
            @PathVariable MultiDevice multiDevice
    ) {
        try {
            UserDto updatedUser = userService.updateMultiDevice(userId, multiDevice);

            return ResponseEntity.ok(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Multi-device setting updated successfully",
                    updatedUser,
                    LocalDateTime.now()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiResponse<>(
                    false,
                    HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Failed to update multi-device setting: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ));
        }
    }

}
