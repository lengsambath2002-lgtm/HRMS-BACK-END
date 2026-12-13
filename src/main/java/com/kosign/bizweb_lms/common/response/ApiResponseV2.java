package com.kosign.bizweb_lms.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class ApiResponseV2<T> {
    private  boolean status;
    private String message;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private T payload;
    private Pagination pagination;
    private LocalDateTime date;
}
