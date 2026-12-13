package com.kosign.bizweb_lms.overtime.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Month detail in year summary.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalanceMonthDetailDto {
    private Integer month;
    private Integer userCount; // Number of users with data in this month
    private Double totalHoursUsed; // Total hours used across all users
    private Integer totalSessions; // Total sessions across all users
}


