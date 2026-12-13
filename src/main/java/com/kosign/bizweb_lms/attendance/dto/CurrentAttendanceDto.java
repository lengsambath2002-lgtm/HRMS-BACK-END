package com.kosign.bizweb_lms.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class CurrentAttendanceDto {

    long current_present_count;
    long current_absent_count;


}
