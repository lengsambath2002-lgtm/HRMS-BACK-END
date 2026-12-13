package com.kosign.bizweb_lms.schedule.dto;

import com.kosign.bizweb_lms.schedule.model.HourSet;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class WorkHourResponse {
    private Long id;
    private String workType;
    private List<HourSetResponse> hourSets;
}
