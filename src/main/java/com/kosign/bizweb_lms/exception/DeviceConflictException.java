package com.kosign.bizweb_lms.exception;

public class DeviceConflictException extends RuntimeException {
    public DeviceConflictException(String message) {
        super(message);
    }

    public DeviceConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}

