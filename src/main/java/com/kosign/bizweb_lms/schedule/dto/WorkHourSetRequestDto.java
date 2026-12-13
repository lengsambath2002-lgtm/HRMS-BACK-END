package com.kosign.bizweb_lms.schedule.dto;

import com.kosign.bizweb_lms.schedule.model.WorkType;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class WorkHourSetRequestDto {
    @NotNull(message = "WorkType cannot be null")
    private WorkType workType;
    
    private List<Long> hourSetIds; // Renamed from hour_set_id for consistency
}
