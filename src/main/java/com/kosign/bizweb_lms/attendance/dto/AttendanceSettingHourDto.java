package com.kosign.bizweb_lms.attendance.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalTime;

@Data
public class AttendanceSettingHourDto {
    private Long hourSetId; // store FK instead of "08:00-17:00"
    @JsonFormat(pattern = "HH:mm:ss")
    @Schema(type = "String",example = "08:00:00")
    private LocalTime scanTimeIn;
    @JsonFormat(pattern = "HH:mm:ss")
    @Schema(type = "String",example = "17:00:00")
    private LocalTime scanTimeOut;
}
