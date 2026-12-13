package com.kosign.bizweb_lms.leave.controller;

import com.kosign.bizweb_lms.leave.service.LeaveQueryService;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.common.response.ApiResponseV2;
import com.kosign.bizweb_lms.common.response.PagedResponse;
import com.kosign.bizweb_lms.common.response.Pagination;
import com.kosign.bizweb_lms.common.response.RequestListWithCounts;

import com.kosign.bizweb_lms.leave.dto.LeaveByUserListDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveRequestDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveRequestSummaryResponseDTO;
import com.kosign.bizweb_lms.leave.dto.LeaveResponseDTO;
import com.kosign.bizweb_lms.leave.model.LeaveType;
import com.kosign.bizweb_lms.schedule.model.WorkShift;
import com.kosign.bizweb_lms.leave.service.LeaveBalanceService;
import com.kosign.bizweb_lms.leave.service.LeaveService;
import com.kosign.bizweb_lms.leave.service.LeaveTypeService;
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

    @GetMapping("/overall")
    @Operation(summary = "Get leave status overview", description = "Retrieves overall leave status summary for the logged-in user")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getLeaveStatus() {
        Map<String, Object> status = leaveBalanceService.getLeaveStatus();
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get Leave status successfully",
                status,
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

    @GetMapping("/work_shifts")
    @Operation(summary = "Get work shifts", description = "Retrieves all available work shift options")
    public ResponseEntity<ApiResponse<WorkShift[]>> getWorkShifts() {
        WorkShift[] workShifts = WorkShift.values();
        return ResponseEntity.ok(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Work shifts retrieved successfully",
                workShifts,
                LocalDateTime.now()
        ));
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

    @GetMapping("/get/leave/{leaveTypeId}")
    @Operation(summary = "Get leaves by leave type", description = "Retrieves all leave requests of a specific leave type")
    public ResponseEntity<ApiResponse<List<LeaveResponseDTO>>>getLeaveByLeaveTypeId(@PathVariable("leaveTypeId") String leaveTypeId) throws Exception {
        List<LeaveResponseDTO> leaveResponseDTOS = leaveQueryService.getLeaveByLeaveTypeId(leaveTypeId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get leave by leaveTypeId successfully",
                leaveResponseDTOS,
                LocalDateTime.now()
        ),HttpStatus.OK);
    }

    @GetMapping("/get/leave/login_user/{year}")
    @Operation(summary = "Get leaves by year", description = "Retrieves all leave requests for the logged-in user for a specific year")
    public ResponseEntity<ApiResponse<List<LeaveResponseDTO>>>getLeaveByUserLoginWithYear(int year) throws Exception {
        List<LeaveResponseDTO> leaveResponseDTOS= leaveQueryService.getLeaveByYearWithUserLogin(year);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get leave by year with user login successfully",
                leaveResponseDTOS,
                LocalDateTime.now()
        ),HttpStatus.OK);
    }

    @GetMapping("get/all/leave/department/{departmentId}")
    @Operation(summary = "Get leaves by department", description = "Retrieves paginated list of leave requests for a specific department within a date range")
    public ResponseEntity<ApiResponse<List<LeaveResponseDTO>>>getLeaveByDepartmentId(@PathVariable("departmentId") Long departmentId,@RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                                                     @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                                                     @RequestParam(defaultValue = "0") int page,
                                                                                     @RequestParam int size,
                                                                                     @RequestParam(defaultValue = "DESC") String sortDirection) throws Exception {
        List<LeaveResponseDTO> leaveResponseDTOS= leaveQueryService.getLeaveByDepartment(departmentId,startDate,endDate,page,size, sortDirection);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get Leave by department successfully",
                leaveResponseDTOS,
                LocalDateTime.now()
        ),HttpStatus.OK);
    }

    @GetMapping("/get/all/leave/team/{departmentId}")
    @Operation(summary = "Get leaves by team", description = "Retrieves paginated list of leave requests for team members in a department within a date range")
    public ResponseEntity<ApiResponse<List<LeaveResponseDTO>>>getLeaveByTeam(@PathVariable("departmentId") Long departmentId,@RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                                @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                                @RequestParam(defaultValue = "0") int page,
                                                                @RequestParam int size,
                                                                @RequestParam(defaultValue = "DESC") String sortDirection) throws Exception{
        List<LeaveResponseDTO>leaveResponseDTOS= leaveQueryService.getLeaveByTeamMember(departmentId,startDate,endDate,page,size,sortDirection);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get Leave by team memeber in department successfully",
                leaveResponseDTOS,
                LocalDateTime.now()
        ),HttpStatus.OK);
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
