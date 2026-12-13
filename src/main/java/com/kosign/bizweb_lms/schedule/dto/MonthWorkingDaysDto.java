package com.kosign.bizweb_lms.schedule.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MonthWorkingDaysDto {
    private Long id;
    private Integer year;
    private Integer month;
    private Integer workingDays;
}
