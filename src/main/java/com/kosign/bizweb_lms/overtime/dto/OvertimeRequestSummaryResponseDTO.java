package com.kosign.bizweb_lms.overtime.dto;

import lombok.Data;
import org.springframework.data.domain.Page;

@Data
public class OvertimeRequestSummaryResponseDTO {
    private Page<OverTimeResponseDto> overtimeRequests;
    private Long requestCount;
    private Long pendingCount;
    private Long rejectedCount;
    private Long acceptedCount;
    private Long totalCount;

    public OvertimeRequestSummaryResponseDTO(Page<OverTimeResponseDto> overtimeRequests, Long requestCount, Long pendingCount, Long rejectedCount, Long acceptedCount, Long totalCount) {
        this.overtimeRequests = overtimeRequests;
        this.requestCount = requestCount;
        this.pendingCount = pendingCount;
        this.rejectedCount = rejectedCount;
        this.acceptedCount = acceptedCount;
        this.totalCount = totalCount;
    }
}
