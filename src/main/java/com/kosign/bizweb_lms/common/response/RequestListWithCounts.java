package com.kosign.bizweb_lms.common.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RequestListWithCounts<T> {
    private List<T> data;
    
    @JsonProperty("request_count")
    private Long requestCount;
    
    @JsonProperty("pending_count")
    private Long pendingCount;
    
    @JsonProperty("rejected_count")
    private Long rejectedCount;
    
    @JsonProperty("accepted_count")
    private Long acceptedCount;
    
    @JsonProperty("total_count")
    private Long totalCount;
}
