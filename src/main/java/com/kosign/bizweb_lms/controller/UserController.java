package com.kosign.bizweb_lms.controller;

import com.kosign.bizweb_lms.dto.EmplCompareResponseDto;
import com.kosign.bizweb_lms.dto.EmplSyncResponseDto;
import com.kosign.bizweb_lms.response.ApiResponse;
import com.kosign.bizweb_lms.service.user.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/subordinate")
@RequiredArgsConstructor
@Tag(name = "User / Subordinate", description = "Compare and sync user (employee) info with external BizWeb API")
public class UserController {

    private final UserService userService;

    /**
     * Compare user info with external system.
     * Calls: GET {API_URL}/api/v1/empl/compare/info/{bizplayId}/{organizationId}
     */
    @GetMapping("/compare/info/{bizplayId}/{organizationId}")
    @Operation(summary = "Compare user info", description = "Returns whether user data has changed (isChanged) and current auth/empl info from external API. Uses request Authorization header.")
    public ResponseEntity<ApiResponse<EmplCompareResponseDto.EmplComparePayload>> compareEmplInfo(
            @PathVariable String bizplayId,
            @PathVariable String organizationId
    ) {
        EmplCompareResponseDto result = userService.getEmplCompareInfo(bizplayId, organizationId);
        ApiResponse<EmplCompareResponseDto.EmplComparePayload> response = ApiResponse.<EmplCompareResponseDto.EmplComparePayload>builder()
                .status(Boolean.TRUE.equals(result.getStatus()))
                .statusCode(HttpStatus.OK.value())
                .message(result.getMessage() != null ? result.getMessage() : "User response successfully.")
                .payload(result.getPayload())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.ok(response);
    }

    /**
     * Compare then sync: calls compare API first. Sync and update local only when isChanged=Y and emplInfo has data.
     * When isChanged=N or emplInfo is empty {}, nothing is updated and message indicates "Nothing to update".
     */
    @PostMapping("/sync/{bizplayId}/{organizationId}")
    @Operation(summary = "Compare then sync user", description = "Calls compare API first. Only when isChanged=Y and emplInfo has data, calls sync API and updates local user. Otherwise returns 'Nothing to update'. Uses request Authorization header.")
    public ResponseEntity<ApiResponse<EmplSyncResponseDto.EmplSyncPayload>> syncEmplAndUpdate(
            @PathVariable String bizplayId,
            @PathVariable String organizationId
    ) {
        EmplSyncResponseDto result = userService.compareAndSyncIfChanged(bizplayId, organizationId);
        ApiResponse<EmplSyncResponseDto.EmplSyncPayload> response = ApiResponse.<EmplSyncResponseDto.EmplSyncPayload>builder()
                .status(Boolean.TRUE.equals(result.getStatus()))
                .statusCode(HttpStatus.OK.value())
                .message(result.getMessage() != null ? result.getMessage() : "Employee Info Sync successfully.")
                .payload(result.getPayload())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.ok(response);
    }
}
