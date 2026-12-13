package com.kosign.bizweb_lms.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** Error raised by the local auth service; carries the HTTP status to return. */
@Getter
public class AuthException extends RuntimeException {
    private final HttpStatus status;

    public AuthException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }
}
