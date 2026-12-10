package com.kosign.bizweb_lms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

/**
 * Response from external API: POST /api/v1/empl/sync/{bizplayId}/{organizationId}
 * Payload is the synced employee info (same shape as auth + emplInfo merged).
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class EmplSyncResponseDto {
    private Boolean status;
    private String message;
    private EmplSyncPayload payload;
    private String date;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EmplSyncPayload {
        private String id;
        private String userId;
        private String isUsed;
        private String isMember;
        private String prfl_PHTG;
        private String clph_NTNL_CD;
        @JsonProperty("use_INTT_ID")
        private String use_INTT_ID;
        private String emp_NO;
        private String etr_DT;
        private String eml;
        private String clph_NO;
        private String dvsn_CD;
        private String dvsn_NM;
        private String jbcl_NM;
        private String flnm;
    }
}
