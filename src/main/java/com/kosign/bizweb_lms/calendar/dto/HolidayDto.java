package com.kosign.bizweb_lms.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class HolidayDto {
    private String name;
    private String description;
    private String date;
    private String type;
}
