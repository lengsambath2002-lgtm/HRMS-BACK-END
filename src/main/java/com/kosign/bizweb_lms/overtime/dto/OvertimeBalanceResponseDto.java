package com.kosign.bizweb_lms.overtime.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO for overtime balance.
 * Note: hoursUsed and sessionCount are calculated dynamically from approved overtime requests,
 * not stored in the overtime_balance table.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Overtime balance response")
public class OvertimeBalanceResponseDto {
    @Schema(description = "Balance record ID (null if no balance record exists)", example = "257")
    private Long id;
    
    @Schema(description = "User ID", example = "156")
    private Long userId;
    
    @Schema(description = "User's login ID", example = "sambath")
    private String loginId;
    
    @Schema(description = "Job type (code of one of the company job types)", example = "NON_SW")
    private String jobType;
    
    @Schema(description = "Year", example = "2026")
    private Integer year;
    
    @Schema(description = "Month (1-12)", example = "1")
    private Integer month;
    
    @Schema(description = "Total overtime hours used in this month (calculated from approved overtime requests). For 'X hours Y minutes' display use hoursUsedFormatted.", example = "5.0")
    private Double hoursUsed;
    
    @Schema(description = "Formatted hours used (hours and minutes), e.g. \"5 hours 0 minutes\", \"0 hours 40 minutes\"", example = "5 hours 0 minutes")
    private String hoursUsedFormatted;
    
    @Schema(description = "Number of approved overtime sessions in this month (calculated from approved overtime requests)", example = "2")
    private Integer sessionCount;
    
    @Schema(description = "Monthly limit in hours (stored in overtime_balance table)", example = "12")
    private Double monthlyLimitHours;
    
    @Schema(description = "Formatted monthly limit (hours and minutes), e.g. \"12 hours 0 minutes\"", example = "12 hours 0 minutes")
    private String monthlyLimitHoursFormatted;
    
    @Schema(description = "Remaining overtime hours available for this month (monthlyLimitHours - hoursUsed). For 'X hours Y minutes' display use remainingHoursFormatted.", example = "7.0")
    private Double remainingHours;
    
    @Schema(description = "Formatted remaining hours (hours and minutes), e.g. \"7 hours 0 minutes\"", example = "7 hours 0 minutes")
    private String remainingHoursFormatted;

    /** Person's name, for tables. */
    private String fullName;

    /** Days of the month the record is valid (null = the whole month). */
    private java.time.LocalDate validFrom;
    private java.time.LocalDate validUntil;
}
