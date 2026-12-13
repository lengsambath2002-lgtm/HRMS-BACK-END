package com.kosign.bizweb_lms.attendance.model;

import com.kosign.bizweb_lms.employee.model.User;

import com.kosign.bizweb_lms.employee.dto.ManagerUserDto;
import com.kosign.bizweb_lms.attendance.model.CheckInStatus;
import com.kosign.bizweb_lms.attendance.model.CheckOutStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class NewAttendanceSummary {
    private long id;
    private LocalDate date;
    private User user;
    private ManagerUserDto managerUserDto;
    private List<AttendanceScan> scans;
    private LocalTime check_In_Time = LocalTime.MIN;
    private CheckInStatus checkInStatus;
    private LocalTime check_out_Time = LocalTime.MIN;
    private CheckOutStatus checkOutStatus;
    private String late_check_in_duration;
    private   String early_check_out_duration ;
    private String holiday;
    private String weekend;
}
