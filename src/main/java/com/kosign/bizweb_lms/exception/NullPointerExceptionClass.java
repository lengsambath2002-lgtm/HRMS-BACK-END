package com.kosign.bizweb_lms.exception;

public class NullPointerExceptionClass extends RuntimeException{

    public NullPointerExceptionClass(String message) {
        super(message);
    }

    public NullPointerExceptionClass(String message, Throwable cause) {
        super(message, cause);
    }

}
