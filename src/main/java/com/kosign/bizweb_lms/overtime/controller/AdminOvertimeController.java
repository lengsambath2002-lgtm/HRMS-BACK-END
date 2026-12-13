package com.kosign.bizweb_lms.overtime.controller;

import com.kosign.bizweb_lms.overtime.dto.OverTimeRequestDTO;
import com.kosign.bizweb_lms.overtime.dto.OverTimeResponseDto;
import com.kosign.bizweb_lms.overtime.model.Overtime;
import com.kosign.bizweb_lms.overtime.model.OvertimeRequestTime;
import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.overtime.service.OverTimeRequestService;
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
