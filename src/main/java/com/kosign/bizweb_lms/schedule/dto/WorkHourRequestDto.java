package com.kosign.bizweb_lms.schedule.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class WorkHourRequestDto {

    private String workType;
    private List<Long> hour_set_id ;



}
