package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.status.WorkShift;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

@Data
public class LeaveRequestDTO {
    private String leaveTypeId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private WorkShift startShift;
    private WorkShift endShift;
    private List<String> approverBizplayId;
    private String referrerBizplayIds;
    private String file;
}
