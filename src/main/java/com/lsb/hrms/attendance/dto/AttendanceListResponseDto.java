package com.lsb.hrms.attendance.dto;

import com.lsb.hrms.attendance.model.AttendanceSummary;
import lombok.Data;

import java.util.List;

@Data
public class AttendanceListResponseDto {
    private List<AttendanceSummary> attendances;
    private int totalPages;
    private long totalElements;
    private int currentPage;
    private long count_present;
    private long count_absent;
}