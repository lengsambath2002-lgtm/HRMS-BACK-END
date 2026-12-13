package com.kosign.bizweb_lms.schedule.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthWorkingDaysItemDto {
    /** Month (1-12). */
    private Integer month;
    /** Working days in that month (1-31). */
    private Integer workingDays;
}
