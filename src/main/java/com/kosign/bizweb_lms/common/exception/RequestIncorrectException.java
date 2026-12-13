package com.kosign.bizweb_lms.common.exception;

import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class RequestIncorrectException extends RuntimeException{
    private String type;
    public RequestIncorrectException(String type , String message) {
        super(message);
        this.type = type;
    }

}
