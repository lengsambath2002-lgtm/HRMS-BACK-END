package com.kosign.bizweb_lms.employee.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class ManagerDto {

    private Long managerId;
    private String managerName;
    private String loginId;
    private Integer level;
    private String relationshipType;
}
