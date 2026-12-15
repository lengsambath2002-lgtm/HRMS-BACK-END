package com.lsb.hrms.common.exception;

public class BadRequestExceptionClass extends RuntimeException {
    public BadRequestExceptionClass(String message) {
        super(message);
    }
    public BadRequestExceptionClass(String message, Throwable cause) {
        super(message, cause);
    }
}
