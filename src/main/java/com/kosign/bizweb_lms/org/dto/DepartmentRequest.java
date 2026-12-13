package com.kosign.bizweb_lms.org.dto;

import lombok.Data;

/** Create / update a department. Code defaults to the upper-cased name when empty. */
@Data
public class DepartmentRequest {
    private String name;
    private String departmentCode;
    private String parentDepartmentCode;
}
