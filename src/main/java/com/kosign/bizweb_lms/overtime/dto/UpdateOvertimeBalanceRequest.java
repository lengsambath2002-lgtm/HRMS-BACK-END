package com.kosign.bizweb_lms.overtime.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO for updating overtime balance for an employee.
 * Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests,
 * only monthlyLimitHours can be updated.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateOvertimeBalanceRequest {
    @Schema(description = "Month (1-12). Required if updating balance.", example = "1", minimum = "1", maximum = "12")
    private Integer month;
    
    @Schema(description = "Year. Required if updating balance.", example = "2025")
    private Integer year;
    
    @Schema(description = "Monthly limit in hours (overrides default based on job type). Optional.", example = "40")
    private Double monthlyLimitHours;
}


