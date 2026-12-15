package com.lsb.hrms.org.dto;

import lombok.Data;

import java.time.LocalDate;
@Data
public class ManagerApproveLineDTO {
    private String loginId;
    /** the approver's name, so a finished request can show who decided */
    private String fullName;
    private LocalDate dateTime;
}
    