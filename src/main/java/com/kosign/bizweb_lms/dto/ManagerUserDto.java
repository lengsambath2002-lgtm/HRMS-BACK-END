package com.kosign.bizweb_lms.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;


import java.util.List;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class ManagerUserDto {

    private Long userId;
    private String userName;
    private String bizplayId;
    private List<ManagerDto> managers;
}
