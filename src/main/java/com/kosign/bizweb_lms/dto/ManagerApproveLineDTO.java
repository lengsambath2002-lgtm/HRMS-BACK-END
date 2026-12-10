package com.kosign.bizweb_lms.dto;

import lombok.Data;

import java.time.LocalDate;
@Data
public class ManagerApproveLineDTO {
    private String loginId;
    private LocalDate dateTime;
}
    