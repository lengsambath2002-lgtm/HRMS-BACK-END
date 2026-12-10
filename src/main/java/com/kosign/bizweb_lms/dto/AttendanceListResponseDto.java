package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.AttendanceSummary;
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