package com.kosign.bizweb_lms.common.exception;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@AllArgsConstructor
@NoArgsConstructor
@Data
public class CustomErrorMessage {
    private int status;
    private String error;
    private String message;
    private LocalDateTime timestamp;
}
