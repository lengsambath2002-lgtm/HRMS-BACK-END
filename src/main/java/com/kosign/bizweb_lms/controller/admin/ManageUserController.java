package com.kosign.bizweb_lms.controller.admin;


import com.kosign.bizweb_lms.dto.ManagerUserDto;
import com.kosign.bizweb_lms.dto.UserDto;
import com.kosign.bizweb_lms.model.ManageUser;

import com.kosign.bizweb_lms.model.User;
import com.kosign.bizweb_lms.model.request.AssignManagerLevelRequest;
import com.kosign.bizweb_lms.model.status.MultiDevice;
import com.kosign.bizweb_lms.response.ApiResponse;
import com.kosign.bizweb_lms.service.managerUser.ManageUserSevice;
import com.kosign.bizweb_lms.service.user.UserService;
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

    @PostMapping("/{bizplayId}/assign-managers")
    @Operation(summary = "Assign managers to user", description = "Assigns one or more managers to a user by bizplay ID")
    public ResponseEntity<ApiResponse<List<ManagerUserDto>>> assignManagers(
            @PathVariable List<String> bizplayId,
            @RequestBody(required = false) List<AssignManagerLevelRequest> requests) throws Exception{
        // Filter out invalid/default requests
        List<AssignManagerLevelRequest> validRequests = filterValidRequests(requests);
        List<ManagerUserDto> assignments = manageUserSevice.assignManagers(bizplayId, validRequests);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Manager assignment completed successfully",
                assignments,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PutMapping("/{bizplayId}/assign-managers")
    @Operation(summary = "Update manager assignments", description = "Updates the manager assignments for a user by bizplay ID")
    public ResponseEntity<ApiResponse<List<ManagerUserDto>>> updateAssignManagers(
            @PathVariable List<String> bizplayId,
            @RequestBody(required = false) List<AssignManagerLevelRequest> requests) throws Exception {
            // Filter out invalid/default requests
            List<AssignManagerLevelRequest> validRequests = filterValidRequests(requests);
            List<ManagerUserDto> managerUserDto = manageUserSevice.updateAssignManagers(bizplayId, validRequests);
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
     * - managerBizplayId is null, empty, or equals "string" (default placeholder)
     * - level is null or equals 0 (default/invalid value)
     */
    private List<AssignManagerLevelRequest> filterValidRequests(List<AssignManagerLevelRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return null;
        }
        
        List<AssignManagerLevelRequest> validRequests = requests.stream()
                .filter(req -> req != null)
                .filter(req -> {
                    String managerBizplayId = req.getManagerBizplayId();
                    Integer level = req.getLevel();
                    
                    // Check if managerBizplayId is valid (not null, not empty, not "string")
                    boolean isValidManagerId = managerBizplayId != null 
                            && !managerBizplayId.trim().isEmpty() 
                            && !managerBizplayId.equals("string");
                    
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

    @GetMapping("/{bizplayId}/managers")
    @Operation(summary = "Get user with managers", description = "Retrieves a user and their assigned managers by bizplay ID")
    public ResponseEntity<ApiResponse<List<ManagerUserDto>>> getUserWithManagers(@PathVariable List<String> bizplayId) throws Exception {

        List<ManagerUserDto> userWithManagers = manageUserSevice.getUserWithManagersDto(bizplayId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get managerUser by bizplayid successfully",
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
