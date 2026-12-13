package com.kosign.bizweb_lms.overtime.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for overtime balance year summary with detailed information.
 * Shows list of months that have overtime balance data for users in a given year,
 * including month-by-month breakdown with statistics.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalanceYearSummaryDto {
    private Integer year;
    private List<Integer> months; // List of months (1-12) that have data
    private Integer totalUsers; // Total users in organization
    private Integer totalMonths; // Number of months with data
    private List<OvertimeBalanceMonthDetailDto> monthDetails; // Detailed breakdown by month
    private Double totalHoursUsed; // Total hours used across all users for the year
    private Integer totalSessions; // Total sessions across all users for the year
}


