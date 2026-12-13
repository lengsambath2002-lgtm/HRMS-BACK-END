package com.kosign.bizweb_lms.leave.dto;

import com.kosign.bizweb_lms.schedule.model.WorkShift;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
@Data
public class LeaveResponse {
    private String leaveTypeId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private WorkShift startShift;
    private WorkShift endShift;
    private List<String> approverLoginId;
    //    private List<String> referrerLoginIds;
    private String referrerLoginIds;
}
