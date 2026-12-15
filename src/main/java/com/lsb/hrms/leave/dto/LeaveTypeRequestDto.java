package com.lsb.hrms.leave.dto;

import jakarta.persistence.Column;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class LeaveTypeRequestDto {

    private String id;
    private String name;
    private String description;
}
