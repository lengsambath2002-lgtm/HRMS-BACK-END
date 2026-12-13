package com.kosign.bizweb_lms.overtime.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * User summary in year summary response.
 * Shows total hours and sessions for a user across all months in a year.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalanceUserSummaryDto {
    private String loginId;
    private Integer userCount; // Always 1 for individual user summary
    private Double totalHoursUsed; // Total hours used by this user across all months
    private Integer totalSessions; // Total sessions by this user across all months
}


