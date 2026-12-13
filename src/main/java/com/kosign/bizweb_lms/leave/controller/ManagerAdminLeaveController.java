package com.kosign.bizweb_lms.leave.controller;

import com.kosign.bizweb_lms.leave.service.LeaveApprovalService;

import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.leave.service.LeaveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/manager/admin/leave")
@RequiredArgsConstructor
@Tag(name = "Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
public class ManagerAdminLeaveController {
    private final LeaveApprovalService leaveApprovalService;

    @PutMapping("/updateLeave/{leave_id}/{leaveStatus}")
    @Operation(summary = "Update leave request status", description = "Updates the status of one or more leave requests for a specific user")
    public ResponseEntity<ApiResponse<String>> updateStatus(
            @PathVariable LeaveStatus leaveStatus,
            @PathVariable("leave_id") List<Long> leaveId) {

        leaveApprovalService.updateLeaveStatus(leaveId, leaveStatus);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Update Leave Status successfully",
                null,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }
}