package com.kosign.bizweb_lms.leave.controller;

import com.kosign.bizweb_lms.leave.service.LeaveQueryService;
import com.kosign.bizweb_lms.leave.dto.LeaveRequestSummaryResponseDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveResponseDTO;
import com.kosign.bizweb_lms.common.response.ApiResponseV2;
import com.kosign.bizweb_lms.common.response.PagedResponse;
import com.kosign.bizweb_lms.common.response.Pagination;
import com.kosign.bizweb_lms.common.response.RequestListWithCounts;
import com.kosign.bizweb_lms.leave.service.LeaveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import com.kosign.bizweb_lms.leave.service.LeaveApprovalService;
import com.kosign.bizweb_lms.leave.model.LeaveStatus;
import org.springframework.web.bind.annotation.*;

/** Other people's leave requests: managers and HR list and approve them under /team (by permission), HR deletes them under /admin. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Leave management")
public class LeaveManagementController {

    private final LeaveService leaveService;
    private final LeaveQueryService leaveQueryService;
    private final LeaveApprovalService leaveApprovalService;

    @DeleteMapping("/admin/leave-requests/{leaveId}")
    @Operation(summary = "Delete a leave request (HR admins)",
            description = "Deletes a leave request of the signed-in HR admin's company, with its history and attachment.")
    public ResponseEntity<com.kosign.bizweb_lms.common.response.ApiResponse<Void>> deleteLeave(@PathVariable Long leaveId) {
        leaveService.deleteLeaveAsHr(leaveId);
        return ResponseEntity.ok(new com.kosign.bizweb_lms.common.response.ApiResponse<>(true, 200, "Leave request deleted.", null, java.time.LocalDateTime.now()));
    }

    @GetMapping("/team/leave-requests")
    @Operation(
        summary = "Get all leave requests with status counts",
        description = "Retrieves paginated list of all leave requests within a date range for managers/admins. " +
                     "Returns status counts (REQUEST, PENDING, REJECTED, ACCEPTED) in the payload. " +
                     "HR_ADMIN can view all requests (excluding their own). " +
                     "MANAGER_ADMIN can view requests where they are assigned as approver."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Successfully retrieved leave requests",
                    content = @Content(schema = @Schema(implementation = ApiResponseV2.class))),
        @ApiResponse(responseCode = "403", description = "Forbidden - User does not have permission",
                    content = @Content(schema = @Schema(implementation = ApiResponseV2.class)))
    })
    public ResponseEntity<ApiResponseV2<RequestListWithCounts<LeaveResponseDTO>>> getAllLeaveRequest(
            @Parameter(description = "Start date of the date range (YYYY-MM-DD)", required = true, example = "2026-01-01")
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            
            @Parameter(description = "End date of the date range (YYYY-MM-DD)", required = true, example = "2026-02-28")
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            
            @Parameter(description = "Page number (0-indexed)", example = "0")
            @RequestParam(defaultValue = "0") int page,
            
            @Parameter(description = "Number of records per page", required = true, example = "20")
            @RequestParam int size,
            
            @Parameter(description = "Sort direction (ASC or DESC)", example = "DESC")
            @RequestParam(defaultValue = "DESC") String sortDirection,
            
            @Parameter(description = "Department code filter (optional)", example = "ENG")
            @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsn_CD){
        try {
            LeaveRequestSummaryResponseDTO summaryResponse = leaveQueryService.getAllLeavRequest(startDate, endDate, page, size, sortDirection, dvsn_CD);
            Page<LeaveResponseDTO> dataPage = summaryResponse.getLeaveRequests();
            
            PagedResponse<LeaveResponseDTO> response = new PagedResponse<>(
                    dataPage.getContent(),
                    new Pagination(dataPage)
            );
            
            RequestListWithCounts<LeaveResponseDTO> payloadWithCounts = new RequestListWithCounts<>(
                    dataPage.getContent(),
                    summaryResponse.getRequestCount(),
                    summaryResponse.getPendingCount(),
                    summaryResponse.getRejectedCount(),
                    summaryResponse.getAcceptedCount(),
                    summaryResponse.getTotalCount()
            );

            return new ResponseEntity<>(ApiResponseV2.<RequestListWithCounts<LeaveResponseDTO>>builder()
                    .status(true)
                    .message("Get all Leave Request successfully")
                    .payload(payloadWithCounts)
                    .pagination(response.getPagination())
                    .date(LocalDateTime.now())
                    .build(), HttpStatus.OK);
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e;
        } catch (Exception e) {
            return new ResponseEntity<>(ApiResponseV2.<RequestListWithCounts<LeaveResponseDTO>>builder()
                    .status(false)
                    .message("Fail to Get all Leave Request: " + e.getMessage())
                    .payload(null)
                    .pagination(null)
                    .date(LocalDateTime.now())
                    .build(), HttpStatus.FORBIDDEN);
        }
    }

    @PutMapping("/team/leave-requests/{leave_id}/status/{leaveStatus}")
    @Operation(summary = "Update leave request status", description = "Updates the status of one or more leave requests for a specific user")
    public ResponseEntity<com.kosign.bizweb_lms.common.response.ApiResponse<String>> updateStatus(
            @PathVariable LeaveStatus leaveStatus,
            @PathVariable("leave_id") List<Long> leaveId) {

        leaveApprovalService.updateLeaveStatus(leaveId, leaveStatus);
        return new ResponseEntity<>(new com.kosign.bizweb_lms.common.response.ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Update Leave Status successfully",
                null,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }
}
