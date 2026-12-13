package com.kosign.bizweb_lms.overtime.controller;

import com.kosign.bizweb_lms.overtime.service.OvertimeQueryService;
import com.kosign.bizweb_lms.overtime.dto.OverTimeResponseDto;
import com.kosign.bizweb_lms.overtime.dto.OvertimeRequestSummaryResponseDTO;
import com.kosign.bizweb_lms.common.response.ApiResponseV2;
import com.kosign.bizweb_lms.common.response.PagedResponse;
import com.kosign.bizweb_lms.common.response.Pagination;
import com.kosign.bizweb_lms.common.response.RequestListWithCounts;
import com.kosign.bizweb_lms.overtime.service.OverTimeRequestService;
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
import com.kosign.bizweb_lms.overtime.service.OvertimeApprovalService;
import com.kosign.bizweb_lms.overtime.model.OverTimeStatus;
import org.springframework.web.bind.annotation.*;

/** Other people's overtime requests: managers and HR list and approve them under /team (by permission), HR deletes them under /admin. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Overtime management")
public class OvertimeManagementController {

    private final OverTimeRequestService overTimeRequestService;
    private final OvertimeQueryService overtimeQueryService;
    private final OvertimeApprovalService overtimeApprovalService;

    @DeleteMapping("/admin/overtime-requests/{overtimeId}")
    @io.swagger.v3.oas.annotations.Operation(summary = "Delete an overtime request (HR admins)",
            description = "Deletes an overtime request of the signed-in HR admin's company, with its approvals and history.")
    public ResponseEntity<com.kosign.bizweb_lms.common.response.ApiResponse<Void>> deleteOvertime(@PathVariable Long overtimeId) {
        overTimeRequestService.deleteOvertimeAsHr(overtimeId);
        return ResponseEntity.ok(new com.kosign.bizweb_lms.common.response.ApiResponse<>(true, 200, "Overtime request deleted.", null, LocalDateTime.now()));
    }

    @GetMapping("/team/overtime-requests")
    @Operation(
        summary = "Get all overtime requests with status counts",
        description = "Retrieves paginated list of all overtime requests within a date range for managers/admins. " +
                     "Returns status counts (REQUEST, PENDING, REJECTED, ACCEPTED) in the payload. " +
                     "HR_ADMIN can view all requests (excluding their own). " +
                     "MANAGER_ADMIN can view requests where they are assigned as approver."
    )
    @ApiResponses(value = {
        @ApiResponse(responseCode = "200", description = "Successfully retrieved overtime requests",
                    content = @Content(schema = @Schema(implementation = ApiResponseV2.class))),
        @ApiResponse(responseCode = "500", description = "Internal Server Error",
                    content = @Content(schema = @Schema(implementation = ApiResponseV2.class)))
    })
    public ResponseEntity<ApiResponseV2<RequestListWithCounts<OverTimeResponseDto>>> findAllOvertimeRequest(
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
            @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsn_CD
            ){
        try {
            OvertimeRequestSummaryResponseDTO summaryResponse = overtimeQueryService.findAllOvertimeRequest(startDate, endDate, dvsn_CD, page, size, sortDirection);
            Page<OverTimeResponseDto> overtimeRequestPage = summaryResponse.getOvertimeRequests();
            
            PagedResponse<OverTimeResponseDto> response = new PagedResponse<>(
                    overtimeRequestPage.getContent(),
                    new Pagination(overtimeRequestPage)
            );
            
            RequestListWithCounts<OverTimeResponseDto> payloadWithCounts = new RequestListWithCounts<>(
                    overtimeRequestPage.getContent(),
                    summaryResponse.getRequestCount(),
                    summaryResponse.getPendingCount(),
                    summaryResponse.getRejectedCount(),
                    summaryResponse.getAcceptedCount(),
                    summaryResponse.getTotalCount()
            );
            
            return new ResponseEntity<>(ApiResponseV2.<RequestListWithCounts<OverTimeResponseDto>>builder()
                    .status(true)
                    .message("Find all overtime Request successfully")
                    .payload(payloadWithCounts)
                    .pagination(response.getPagination())
                    .date(LocalDateTime.now())
                    .build(), HttpStatus.OK);
        } catch (Exception e) {
            return new ResponseEntity<>(ApiResponseV2.<RequestListWithCounts<OverTimeResponseDto>>builder()
                    .status(false)
                    .message("Fail to Find all overtime Request: " + e.getMessage())
                    .payload(null)
                    .pagination(null)
                    .date(LocalDateTime.now())
                    .build(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PutMapping("/team/overtime-requests/{overtime_request_id}/status/{overtimeStatus}")
    @Operation(summary = "Update overtime request status", description = "Updates the status of one or more overtime requests for a specific user")
    public ResponseEntity<com.kosign.bizweb_lms.common.response.ApiResponse<String>> updateOverTimeRequest (
            @PathVariable("overtimeStatus") OverTimeStatus overTimeStatus,
            @PathVariable("overtime_request_id") List<Long> overtimeRequestId) {
        try {
            overtimeApprovalService.updateOverTimeStatus(overtimeRequestId, overTimeStatus);
            return new ResponseEntity<>(new com.kosign.bizweb_lms.common.response.ApiResponse<>(
                    true,
                    HttpStatus.OK.value(),
                    "Update Overtime Request Status successfully",
                    null,
                    LocalDateTime.now()
            ), HttpStatus.OK);
        } catch (com.kosign.bizweb_lms.common.exception.AuthException e) {
            throw e; // e.g. 404 for another company's request
        } catch (Exception e) {
            return new ResponseEntity<>(new com.kosign.bizweb_lms.common.response.ApiResponse<>(
                    false,
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                    "Fail to Update: " + e.getMessage(),
                    null,
                    LocalDateTime.now()
            ), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
