package com.kosign.bizweb_lms.leave.dto;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class SubordinateLeaveBalance {
    private Long userId;
    private String subordinateName;
    private String internalId;
    private String position;
    private LocalDate hiredDate;
    private List<Map<String, Object>> leaveBalanceSummary;
}
