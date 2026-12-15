package com.lsb.hrms.leave.controller;

import com.lsb.hrms.leave.service.LeaveQueryService;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.common.response.ApiResponseV2;
import com.lsb.hrms.common.response.PagedResponse;
import com.lsb.hrms.common.response.Pagination;
import com.lsb.hrms.common.response.RequestListWithCounts;

import com.lsb.hrms.leave.dto.LeaveByUserListDTO;
import com.lsb.hrms.leave.dto.LeaveRequestDTO;
import com.lsb.hrms.leave.dto.LeaveRequestSummaryResponseDTO;
import com.lsb.hrms.leave.dto.LeaveResponseDTO;
import com.lsb.hrms.leave.model.LeaveType;
import com.lsb.hrms.schedule.model.WorkShift;
import com.lsb.hrms.leave.service.LeaveBalanceService;
import com.lsb.hrms.leave.service.LeaveService;
import com.lsb.hrms.leave.service.LeaveTypeService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/leave")
public class LeaveController {
    private final LeaveService leaveService;
    private final LeaveQueryService leaveQueryService;
    private final LeaveBalanceService leaveBalanceService;
    private final LeaveTypeService leaveTypeService;

    @PostMapping("/{leaveId}/cancel")
    @Operation(summary = "Cancel my leave request",
            description = "The signed-in employee cancels their own request before the final approval. It is kept as CANCELLED and the approvers are notified.")
    public ResponseEntity<ApiResponse<Void>> cancelMyLeave(@PathVariable Long leaveId) {
        leaveService.cancelMyLeave(leaveId);
        return ResponseEntity.ok(new ApiResponse<>(true, 200, "Leave request cancelled.", null, LocalDateTime.now()));
    }

    @GetMapping("/leave_types")
    @Operation(summary = "Get all leave types", description = "Retrieves a list of all available leave types in the system")
    public ResponseEntity<ApiResponse<List<LeaveType>>> listLeaveTypes() {
        List<LeaveType> leaveTypes = leaveTypeService.listLeaveType();
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get listLeaveTypes successfully",
                leaveTypes,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PostMapping("/request")
    @Operation(summary = "Create leave request", description = "Creates a new leave request for the logged-in user")
    public ResponseEntity<ApiResponse<LeaveResponseDTO>> requestLeave(@RequestBody LeaveRequestDTO leaveRequestDTO) throws Exception {
        LeaveResponseDTO leaveResponseDTO= leaveService.requestLeave(leaveRequestDTO);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Request leave successfully",
                leaveResponseDTO,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/my_leaves")
    @Operation(
        summary = "Get logged-in user's leaves with status counts",
        description = "Retrieves paginated list of leave requests for the logged-in user within a date range. " +
                     "Payload includes request_count, pending_count, rejected_count, accepted_count, total_count (REQUEST + PENDING)."
    )
    public ResponseEntity<ApiResponseV2<RequestListWithCounts<LeaveResponseDTO>>> getUserLeaves(
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam int size,
            @RequestParam(defaultValue = "DESC") String sortDirection) throws Exception {
        LeaveRequestSummaryResponseDTO summaryResponse = leaveQueryService.getLoggedInUserLeavesWithCounts(startDate, endDate, page, size, sortDirection);
        Page<LeaveResponseDTO> leavesPage = summaryResponse.getLeaveRequests();
        PagedResponse<LeaveResponseDTO> response = new PagedResponse<>(
                leavesPage.getContent(),
                new Pagination(leavesPage)
        );
        RequestListWithCounts<LeaveResponseDTO> payloadWithCounts = new RequestListWithCounts<>(
                leavesPage.getContent(),
                summaryResponse.getRequestCount(),
                summaryResponse.getPendingCount(),
                summaryResponse.getRejectedCount(),
                summaryResponse.getAcceptedCount(),
                summaryResponse.getTotalCount()
        );
        return new ResponseEntity<>(new ApiResponseV2<>(
                true,
                "Get Leave successfully",
                payloadWithCounts,
                response.getPagination(),
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/getLeaveBy/{leave_Id}")
    @Operation(summary = "Get leave request by ID", description = "Retrieves a specific leave request by its ID")
    public ResponseEntity<ApiResponse<LeaveResponseDTO>>getLeaveById(@PathVariable("leave_Id")Long leave_Id) throws Exception {
        LeaveResponseDTO optionalLeave = leaveQueryService.getLeaveById(leave_Id);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                " Get Request leave by Id successfully",
                optionalLeave,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/get/all/leave/team/calendar")
    @Operation(summary = "Get all leave in timeframe (LoggedIn user is excluded)")
    public ResponseEntity<ApiResponse<List<LeaveByUserListDTO>>> getAllLeavesInTimeframe(
            @RequestParam("start_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("end_date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "dvsn_CD", required = false, defaultValue = "") String dvsn_CD
    ) {
        List<LeaveByUserListDTO> leaveByUserListDTOList = leaveQueryService
                .getAllLeavesInTimeframe(startDate, endDate, dvsn_CD);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "✅ Successfully fetched leave records",
                leaveByUserListDTOList,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }


}
