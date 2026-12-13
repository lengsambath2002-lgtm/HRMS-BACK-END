package com.kosign.bizweb_lms.attendance.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class UserAttendancePresentResponseDto {
    /** Attendance records for the date range (startDate–endDate). */
    private List<UserAttendanceDto> attendance;
    /** Total late check-in count in the date range. */
    private int lateCount;
    /** Total missed check-in count in the date range. */
    private int missedCount;
}
