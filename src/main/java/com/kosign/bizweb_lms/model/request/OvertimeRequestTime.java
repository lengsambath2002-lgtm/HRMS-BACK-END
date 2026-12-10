package com.kosign.bizweb_lms.model.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kosign.bizweb_lms.dto.OverTimeRequestDTO;
import com.kosign.bizweb_lms.model.status.OverTimeType;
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
