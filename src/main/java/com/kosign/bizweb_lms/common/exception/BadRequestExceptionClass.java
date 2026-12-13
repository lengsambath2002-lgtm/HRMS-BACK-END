package com.kosign.bizweb_lms.common.exception;

public class BadRequestExceptionClass extends RuntimeException {
    public BadRequestExceptionClass(String message) {
        super(message);
    }
    public BadRequestExceptionClass(String message, Throwable cause) {
        super(message, cause);
    }
}
