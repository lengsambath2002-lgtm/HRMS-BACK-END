package com.kosign.bizweb_lms.schedule.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthWorkingDaysBatchRequestDto {
    /** Year (e.g. 2025). */
    private Integer year;
    /** List of month + workingDays entries (e.g. month 1 → 22, month 2 → 20, ...). */
    private List<MonthWorkingDaysItemDto> months;
}
