package com.kosign.bizweb_lms.overtime.controller;

import com.kosign.bizweb_lms.overtime.service.OvertimeApprovalService;

import com.kosign.bizweb_lms.overtime.model.OverTimeStatus;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.overtime.service.OverTimeRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("manager/admin/overtime")
@RequiredArgsConstructor
@Tag(name = "Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
public class ManagerAdminOverTimeRequestController {
    private final OvertimeApprovalService overtimeApprovalService;



    @PutMapping("/updateOvertime/{overtime_request_id}/{overtimeStatus}")
    @Operation(summary = "Update overtime request status", description = "Updates the status of one or more overtime requests for a specific user")
    public ResponseEntity<ApiResponse<String>> updateOverTimeRequest (
            @PathVariable("overtimeStatus") OverTimeStatus overTimeStatus,
            @PathVariable("overtime_request_id") List<Long> overtimeRequestId) {
        try {
            overtimeApprovalService.updateOverTimeStatus(overtimeRequestId, overTimeStatus);
            return new ResponseEntity<>(new ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Update Overtime Request Status successfully",
                    null,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e; // e.g. 404 for another company's request
        } catch (Exception e) {
            return new ResponseEntity<>(new ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Update: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
