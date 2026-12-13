package com.kosign.bizweb_lms.overtime.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Response DTO for overtime balance year summary by users.
 * Shows list of users with their overtime balance details for each month in the year.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalanceYearSummaryResponseDto {
    private Integer year;
    private List<OvertimeBalanceUserYearSummaryDto> users; // List of users with their year data
}
