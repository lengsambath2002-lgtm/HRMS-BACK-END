package com.kosign.bizweb_lms.schedule.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class HourSetResponse {

    private Long id;
    private String  startWorkTime;
    private String endWorkTime;
}
