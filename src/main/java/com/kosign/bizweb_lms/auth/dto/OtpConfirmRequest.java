package com.kosign.bizweb_lms.auth.dto;

import lombok.Data;

@Data
public class OtpConfirmRequest {
    private String userId;
    private String useInttId;
    private String otpCode;
}
