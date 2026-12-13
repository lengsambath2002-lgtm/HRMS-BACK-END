package com.kosign.bizweb_lms.employee.controller;

import com.kosign.bizweb_lms.employee.dto.UserDto;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.employee.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/new/manager/admin/user_management")
@RequiredArgsConstructor
@Tag(name = "New/Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
public class NewManagerAdminUserManagementController {

    private final UserService userService;

    @GetMapping("/allUser/{useInttId}")
    @Operation(summary = "Get all users by organization", description = "useInttId = organization ID. Returns all users in that organization (HR_ADMIN only).")
    public ResponseEntity<ApiResponse<List<UserDto>>> getAllUsers(
            @PathVariable String useInttId) {
        List<UserDto> list = userService.getAllUser(useInttId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get All Users successfully",
                list,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Get user information", description = "Retrieves detailed information for a specific user by user ID")
    public ResponseEntity<ApiResponse<UserDto>> getUserInfo(@PathVariable("userId") Long userId) {
        UserDto userInfo = userService.getOwnUserInfo(userId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get UserInfo successfully",
                userInfo,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PutMapping("remove-user/{loginId}")
    @Operation(summary = "Remove user", description = "Deactivates a user by updating their active status using login ID")
    public ResponseEntity<ApiResponse<String>> removeUser(@PathVariable("loginId") String loginId) {
        userService.removeUserByUpdateActiveStatus(loginId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "removed user successfully.",
                null,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }
}
