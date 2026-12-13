package com.kosign.bizweb_lms.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.checkerframework.checker.units.qual.A;

import java.util.Date;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class HolidayJson {
    private String id;
    private String name;
    private String day;
    private String date;
    private String countryId;


}

