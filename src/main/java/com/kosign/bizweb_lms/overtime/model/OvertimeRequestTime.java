package com.kosign.bizweb_lms.overtime.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kosign.bizweb_lms.overtime.dto.OverTimeRequestDTO;
import com.kosign.bizweb_lms.overtime.model.OverTimeType;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

@Data
public class OvertimeRequestTime {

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
}
