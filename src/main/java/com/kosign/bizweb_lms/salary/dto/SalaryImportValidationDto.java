package com.kosign.bizweb_lms.salary.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SalaryImportValidationDto {
    private int rowNumber;
    private String internalId;
    private String employeeId;
    private String employeeName;
    private String team;
    private LocalDate overtimeDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private Double totalHours;
    private Double calTotalHours;
    private BigDecimal basicSalary;
    private Double overtimeFee;
    private Double mealFee;
    private Double totalFee;
    private String objective;
    private String dayOfWeek;
    private String holiday;
}

