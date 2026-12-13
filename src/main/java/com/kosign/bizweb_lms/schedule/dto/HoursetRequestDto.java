package com.kosign.bizweb_lms.schedule.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class HoursetRequestDto {

    @NotBlank(message = "StartWorkTime cannot be blank or null")
    private String startWorkTime;
    
    @NotBlank(message = "EndWorkTime cannot be blank or null")
    private String endWorkTime;

    private Long workHourSetId; // ID of the WorkHourSet to associate with
}
