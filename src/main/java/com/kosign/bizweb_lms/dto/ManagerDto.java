package com.kosign.bizweb_lms.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class ManagerDto {

    private Long managerId;
    private String managerName;
    private String bizplayId;
    private Integer level;
    private String relationshipType;
}
