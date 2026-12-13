package com.kosign.bizweb_lms.attendance.service;

import com.kosign.bizweb_lms.attendance.service.AttendanceService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.LoggerFactory;

@Component
@RequiredArgsConstructor
public class AttendanceScheduler {
    private final AttendanceService attendanceService;
    private static final Logger logger = LoggerFactory.getLogger(AttendanceScheduler.class);
    @Scheduled(cron = "0 * * * * ?")
    public void initializeAttendance(){
        logger.info("Attendance initialization started at: {}", java.time.LocalDateTime.now());
        attendanceService.initializeAttendanceForToday();
        logger.info("Attendance initialization completed at: {}", java.time.LocalDateTime.now());
    }


}
