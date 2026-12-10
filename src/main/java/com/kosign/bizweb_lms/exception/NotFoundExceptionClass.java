package com.kosign.bizweb_lms.exception;

public class NotFoundExceptionClass extends RuntimeException{

    public NotFoundExceptionClass(String message) {
        super(message);
    }

    public NotFoundExceptionClass(String message, Throwable cause) {
        super(message, cause);
    }

}
