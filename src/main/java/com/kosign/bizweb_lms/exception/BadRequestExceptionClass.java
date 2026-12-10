package com.kosign.bizweb_lms.exception;

public class BadRequestExceptionClass extends RuntimeException {
    public BadRequestExceptionClass(String message) {
        super(message);
    }
    public BadRequestExceptionClass(String message, Throwable cause) {
        super(message, cause);
    }
}
