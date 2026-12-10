package com.kosign.bizweb_lms.controller.admin;

import com.kosign.bizweb_lms.dto.OverTimeRequestDTO;
import com.kosign.bizweb_lms.dto.OverTimeResponseDto;
import com.kosign.bizweb_lms.model.request.Overtime;
import com.kosign.bizweb_lms.model.request.OvertimeRequestTime;
import com.kosign.bizweb_lms.response.ApiResponse;
import com.kosign.bizweb_lms.service.overtime.OverTimeRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/admin/overtime")
@RequiredArgsConstructor
public class AdminOvertimeController {

    private final OverTimeRequestService overTimeRequestService;

    @PutMapping("/{overtimeRequestId}")
    public ResponseEntity<ApiResponse<?>> updateOvertime(
            @PathVariable("overtimeRequestId") Long overtimeRequestId,
            @RequestBody OvertimeRequestTime requestTime) {
        OverTimeResponseDto overTimeResponseDto = overTimeRequestService.updateOverTimeInfo(overtimeRequestId,requestTime);
        return new ResponseEntity<>(new ApiResponse<>(
                true,
                HttpStatus.OK.value(),
                "update overtime successfully",
                overTimeResponseDto,
                LocalDateTime.now()
        ), HttpStatus.OK);
    }
}
