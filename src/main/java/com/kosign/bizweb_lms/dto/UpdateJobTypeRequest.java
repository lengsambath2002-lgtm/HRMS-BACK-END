package com.kosign.bizweb_lms.dto;

import com.kosign.bizweb_lms.model.status.JobType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UpdateJobTypeRequest {
    private JobType jobType;
}
