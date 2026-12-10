package com.kosign.bizweb_lms.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

/**
 * Response from external API: GET /api/v1/empl/compare/info/{bizplayId}/{organizationId}
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class EmplCompareResponseDto {
    private Boolean status;
    private String message;
    private EmplComparePayload payload;
    private String date;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EmplComparePayload {
        /** "Y" if employee data has changed compared to local, "N" otherwise */
        private String isChanged;
        /** Auth/master data from external system */
        private AuthResponse authResponse;
        /** Fields updated from external system (e.g. name overrides, merged employee info) */
        private EmplInfo emplInfo;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AuthResponse {
        private String id;
        private String userId;
        private String isUsed;
        private String isMember;
        private String prfl_PHTG;
        private String clph_NTNL_CD;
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

    /**
     * Employee info updated from external system.
     * When all fields are null, serializes as {} (NON_NULL).
     * Can contain any subset of updated fields (flnm, eml, clph_NO, etc.).
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class EmplInfo {
        private String flnm;
        private String eml;
        private String clph_NO;
        private String prfl_PHTG;
        private String jbcl_NM;
        private String dvsn_CD;
        private String dvsn_NM;
    }
}
