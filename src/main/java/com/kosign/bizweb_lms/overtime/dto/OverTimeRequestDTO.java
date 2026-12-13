package com.kosign.bizweb_lms.overtime.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kosign.bizweb_lms.overtime.model.OverTimeType;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

import java.util.List;

@Data
public class OverTimeRequestDTO {

    private LocalDate requestDate;
    private LocalDate overtimeDate;
    private String reason;

    @JsonProperty("start_time")
    private TimeDTO startTime;

    @JsonProperty("end_time")
    private TimeDTO endTime;
    private OverTimeType overTimeType;

    @Setter
    @Getter
    public static class TimeDTO {
        private int hour;
        private int minute;

        // Getters and setters

    }
    private List<String> approverLoginId;
    private String referrerLoginIds;
}
