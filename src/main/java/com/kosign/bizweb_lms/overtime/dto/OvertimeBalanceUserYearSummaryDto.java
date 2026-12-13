package com.kosign.bizweb_lms.overtime.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * User year summary DTO showing overtime balance details for a user across all months in a year.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalanceUserYearSummaryDto {
    private Integer year; // The year
    private String user; // loginId
    private List<OvertimeBalanceMonthDetailDto> monthDetails; // List of months with data
    private Double totalHoursUsed; // Total hours used by this user across all months
    private Integer totalSessions; // Total sessions by this user across all months
}
