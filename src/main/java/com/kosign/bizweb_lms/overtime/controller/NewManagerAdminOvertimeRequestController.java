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

@RestController
@RequestMapping("/new/manager/admin/overtime")
@RequiredArgsConstructor
@Tag(name = "New/Manager/Admin", description = "\uD83D\uDC68\uD83C\uDFFB\u200D\uD83D\uDCBB")
public class NewManagerAdminOvertimeRequestController {
    private final OverTimeRequestService overTimeRequestService;
    private final OvertimeQueryService overtimeQueryService;

    @DeleteMapping("/{overtimeId}")
    @io.swagger.v3.oas.annotations.Operation(summary = "Delete an overtime request (HR admins)",
            description = "Deletes an overtime request of the signed-in HR admin's company, with its approvals and history.")
    public ResponseEntity<com.kosign.bizweb_lms.common.response.ApiResponse<Void>> deleteOvertime(@PathVariable Long overtimeId) {
        overTimeRequestService.deleteOvertimeAsHr(overtimeId);
        return ResponseEntity.ok(new com.kosign.bizweb_lms.common.response.ApiResponse<>(true, 200, "Overtime request deleted.", null, LocalDateTime.now()));
    }


    @GetMapping("/allOvertimeRequest")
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
}
