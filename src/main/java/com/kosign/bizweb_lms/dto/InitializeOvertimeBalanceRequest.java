package com.kosign.bizweb_lms.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Initialize overtime_balance rows for a given period.
 * Organization is automatically determined from the logged-in admin user.
 *
 * - year: required
 * - month: optional (1-12). If omitted, initialize all months (1-12).
 *   Note: Use 1 not 01 — leading zeros in JSON numbers are invalid.
 * - swMonthlyLimitHours / nonSwMonthlyLimitHours: optional overrides for monthly_limit_hours by job type.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InitializeOvertimeBalanceRequest {
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2025")
    private Integer year;
    @Schema(description = "Month 1-12. Use 1 not 01 (leading zeros are invalid JSON)", example = "1")
    private Integer month;
    @Schema(example = "40")
    private Double swMonthlyLimitHours;
    @Schema(example = "12")
    private Double nonSwMonthlyLimitHours;
}

