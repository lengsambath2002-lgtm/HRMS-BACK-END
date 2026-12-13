package com.kosign.bizweb_lms.leave.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpdateLeaveBalanceRequest {
    /**
     * Map of leave type IDs to balance days
     * Valid leave type IDs: ANNUAL_LEAVE, SICK_LEAVE, SPECIAL_LEAVE, MATERNITY_LEAVE, WORK_RELATED_LEAVE
     * You can get all available leave types from GET /leave/leave_types endpoint
     * Example: {"ANNUAL_LEAVE": 20.0, "SICK_LEAVE": 7.0}
     */
    private Map<String, Double> leaveTypeBalances;
    
    /**
     * Year for which to update the leave balance
     * If not provided, defaults to current year
     * Example: 2026
     */
    private Integer year;
}

