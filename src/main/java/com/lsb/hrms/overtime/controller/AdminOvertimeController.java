package com.lsb.hrms.overtime.controller;

import com.lsb.hrms.overtime.dto.OverTimeRequestDTO;
import com.lsb.hrms.overtime.dto.OverTimeResponseDto;
import com.lsb.hrms.overtime.model.Overtime;
import com.lsb.hrms.overtime.model.OvertimeRequestTime;
import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.overtime.service.OverTimeRequestService;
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
