package com.kosign.bizweb_lms.overtime.controller;

import com.kosign.bizweb_lms.overtime.service.OvertimeApprovalService;
import com.kosign.bizweb_lms.overtime.service.OvertimeQueryService;

import com.kosign.bizweb_lms.overtime.dto.OvertimeRequestSummaryResponseDTO;
import com.kosign.bizweb_lms.overtime.dto.OverTimeRequestDTO;
import com.kosign.bizweb_lms.overtime.dto.OverTimeResponseDto;
import com.kosign.bizweb_lms.overtime.model.OverTimeType;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.common.response.ApiResponseV2;
import com.kosign.bizweb_lms.common.response.PagedResponse;
import com.kosign.bizweb_lms.common.response.Pagination;
import com.kosign.bizweb_lms.common.response.RequestListWithCounts;
import com.kosign.bizweb_lms.overtime.service.OverTimeRequestService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;


@RestController
@RequestMapping("/overtime")
@RequiredArgsConstructor
public class OverTimeRequestController {
    private final OverTimeRequestService overTimeRequestService;
    private final OvertimeApprovalService overtimeApprovalService;
    private final OvertimeQueryService overtimeQueryService;

    @GetMapping("/overtime_types")
    @Operation(summary = "Get all overtime types", description = "Retrieves a list of all available overtime types in the system")
    public ResponseEntity<ApiResponse<List<OverTimeType>>> listOvertimeTypes() {
        List<OverTimeType> overtimeTypes = Arrays.asList(OverTimeType.values());
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get listOvertimeTypes successfully",
                overtimeTypes,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @PostMapping("/{overtimeId}/cancel")
    @Operation(summary = "Cancel my overtime request",
            description = "The signed-in employee cancels their own request before the final approval. It is kept as CANCELLED and the approvers are notified.")
    public ResponseEntity<ApiResponse<Void>> cancelMyOvertime(@PathVariable Long overtimeId) {
        overTimeRequestService.cancelMyOvertime(overtimeId);
        return ResponseEntity.ok(new ApiResponse<>(true, 200, "Overtime request cancelled.", null, LocalDateTime.now()));
    }

    @PostMapping("/request")
    @Operation(summary = "Create overtime request", description = "Creates a new overtime request for the logged-in user")
    public ResponseEntity<ApiResponse<OverTimeResponseDto>> requestOverTime(@RequestBody OverTimeRequestDTO request) {
        OverTimeResponseDto overtimeRequests= overTimeRequestService.requestOverTime(request);
        System.out.println("over : "+ overtimeRequests);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Request OverTime  by user login successfully",
                overtimeRequests,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/my_overtime_request")
    @Operation(
        summary = "Get logged-in user's overtime requests with status counts",
        description = "Retrieves paginated list of overtime requests for the logged-in user within a date range. " +
                     "Payload includes request_count, pending_count, rejected_count, accepted_count, total_count (REQUEST + PENDING)."
    )
    public ResponseEntity<ApiResponseV2<RequestListWithCounts<OverTimeResponseDto>>> getUserOvertimeRequests(
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam int size,
            @RequestParam(defaultValue = "DESC") String sortDirection) {
        OvertimeRequestSummaryResponseDTO summaryResponse = overtimeQueryService.getLoggedInUserOvertimeRequestsWithCounts(startDate, endDate, page, size, sortDirection);
        Page<OverTimeResponseDto> overtimeRequestsPage = summaryResponse.getOvertimeRequests();
        PagedResponse<OverTimeResponseDto> response = new PagedResponse<>(
                overtimeRequestsPage.getContent(),
                new Pagination(overtimeRequestsPage)
        );
        RequestListWithCounts<OverTimeResponseDto> payloadWithCounts = new RequestListWithCounts<>(
                overtimeRequestsPage.getContent(),
                summaryResponse.getRequestCount(),
                summaryResponse.getPendingCount(),
                summaryResponse.getRejectedCount(),
                summaryResponse.getAcceptedCount(),
                summaryResponse.getTotalCount()
        );
        return new ResponseEntity<>(new ApiResponseV2<>(
                true,
                "Get Request OverTime by user login successfully",
                payloadWithCounts,
                response.getPagination(),
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

    @GetMapping("/overtime_request_id/{overTimeRequestId}")
    @Operation(summary = "Get overtime request by ID", description = "Retrieves a specific overtime request by ID for the logged-in user")
    public ResponseEntity<ApiResponse<OverTimeResponseDto>>getOverTimeRequestByOverTimeRequestIdAndUserLogIn(@PathVariable("overTimeRequestId") Long overTimeRequestId){
        OverTimeResponseDto overtimeRequest = overtimeQueryService.getLoggedInUserOvertimeRequestsByOverTimeId(overTimeRequestId);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get OverTime  by user login successfully",
                overtimeRequest,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }

//    @PutMapping("/overTimeRequest/{overtimeRequestId}")
//    public ResponseEntity<ApiResponse<OverTimeResponseDto>>updateOverTimeRequest(@PathVariable("overtimeRequestId") Long overtimeRequestId, @RequestBody OverTimeRequestDTO requestDTO){
//        try {
//            OverTimeResponseDto updateOverTime =  overTimeRequestService.updateOverTimeUserLogIn(overtimeRequestId,requestDTO);
//
//            return new ResponseEntity<>(new ApiResponse<>(
//                    true,
//                    HttpStatus.OK.value(),
//                    "Update OverTime  by user login successfully",
//                    updateOverTime,
//                    LocalDateTime.now()
//            ), HttpStatus.OK);
//        } catch (Exception e) {
//            return new ResponseEntity<>(new ApiResponse<>(
//                    false,
//                HttpStatus.INTERNAL_SERVER_ERROR.value(),
//                    "Fail to update OverTime  by user login: " + e.getMessage(),
//                    null,
//                    LocalDateTime.now()
//            ), HttpStatus.INTERNAL_SERVER_ERROR);
//        }
//    }



    @GetMapping("/get/all/overtime/user_login/{year}")
    @Operation(summary = "Get overtime requests by year", description = "Retrieves all overtime requests for the logged-in user for a specific year")
    public ResponseEntity<ApiResponse<List<OverTimeResponseDto>>>getOvertimeByYearWithUserLogin(@PathVariable("year") int year){
        List<OverTimeResponseDto> overTimeResponseDtos = overtimeQueryService.getOverTimeByYearWithUserLogin(year);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get Overtime by Year successfully",
                overTimeResponseDtos,
                LocalDateTime.now()
        ),HttpStatus.OK);
    }



    @GetMapping("/get/all/overtime/{departmentId}")
    @Operation(summary = "Get overtime requests by department", description = "Retrieves paginated list of overtime requests for a specific department within a date range")
    public ResponseEntity<ApiResponse<List<OverTimeResponseDto>>>getOvertimeByDepartment(@PathVariable("departmentId") Long departmentId,@RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
                                                                                         @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
                                                                                         @RequestParam(defaultValue = "0") int page,
                                                                                         @RequestParam int size,
                                                                                         @RequestParam(defaultValue = "DESC") String sortDirection){
        List<OverTimeResponseDto> overTimeResponseDtos = overtimeQueryService.getOverTimeByDepartment(departmentId,startDate,endDate,page,size,sortDirection);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "Get Overtime by department successfully",
                overTimeResponseDtos,
                LocalDateTime.now()
        ),HttpStatus.OK);
    }

//    @PutMapping("/update_overtime/status/{overtime_ids}")
//    public ResponseEntity<ApiResponse<Boolean>> updateOvertimeStatus(
//            @PathVariable("overtime_ids") Long[] overtimeIds,
//            @RequestParam(name = "overtimeStatus", defaultValue = "REJECTED") String status
//    ){
//        try {
//            boolean isApproved = overtimeApprovalService.updateOvertimeStatus(overtimeIds, status);
//            return new ResponseEntity<>(new ApiResponse<>(
//                    true,
//                    HttpStatus.OK.value(),
//                    "✅ Update Overtime Status to "+isApproved+" successfully",
//                    true,
//                    LocalDateTime.now()
//            ), HttpStatus.OK);
//        } catch (Exception e) {
//            return new ResponseEntity<>(new ApiResponse<>(
//                    false,
//                HttpStatus.INTERNAL_SERVER_ERROR.value(),
//                    "❌ Update fail: " + e.getMessage(),
//                    false,
//                    LocalDateTime.now()
//            ), HttpStatus.INTERNAL_SERVER_ERROR);
//        }
//    }


}
