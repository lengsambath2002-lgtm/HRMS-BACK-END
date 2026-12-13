package com.kosign.bizweb_lms.overtime.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Simple year summary DTO showing users with their totals for the year.
 * Used for GET /admin/overtime_balance/year/{year} endpoint.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OvertimeBalanceYearSummarySimpleDto {
    private Integer year;
    private List<OvertimeBalanceUserSummaryDto> users; // List of users with their year totals
}


