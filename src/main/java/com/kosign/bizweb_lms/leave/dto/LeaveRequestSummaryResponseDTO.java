package com.kosign.bizweb_lms.leave.dto;

import lombok.Data;
import org.springframework.data.domain.Page;

@Data
public class LeaveRequestSummaryResponseDTO {
    private Page<LeaveResponseDTO> leaveRequests;
    private Long requestCount;
    private Long pendingCount;
    private Long rejectedCount;
    private Long acceptedCount;
    private Long totalCount;

    public LeaveRequestSummaryResponseDTO(Page<LeaveResponseDTO> leaveRequests, Long requestCount, Long pendingCount, Long rejectedCount, Long acceptedCount, Long totalCount) {
        this.leaveRequests = leaveRequests;
        this.requestCount = requestCount;
        this.pendingCount = pendingCount;
        this.rejectedCount = rejectedCount;
        this.acceptedCount = acceptedCount;
        this.totalCount = totalCount;
    }
}
