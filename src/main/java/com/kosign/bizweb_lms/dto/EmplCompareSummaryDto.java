package com.kosign.bizweb_lms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.kosign.bizweb_lms.dto.EmplCompareResponseDto.EmplInfo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Per-user compare result for "compare all users by organizationId" API.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class EmplCompareSummaryDto {
    private String bizplayId;
    private String name;
    private String isChanged;
    private EmplInfo emplInfo;
    private String error;
}
