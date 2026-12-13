package com.kosign.bizweb_lms.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** HTTP status for an exception caught in a controller's catch-all block (instead of always 500). */
public final class ApiErrors {

    private ApiErrors() {
    }

    public static HttpStatus statusOf(Throwable e) {
        if (e instanceof NotFoundExceptionClass) return HttpStatus.NOT_FOUND;
        if (e instanceof ForbiddenException) return HttpStatus.FORBIDDEN;
        if (e instanceof org.apache.coyote.BadRequestException || e instanceof IllegalArgumentException) return HttpStatus.BAD_REQUEST;
        if (e instanceof AuthException a) return HttpStatus.valueOf(a.getStatus().value());
        if (e instanceof ResponseStatusException r) return HttpStatus.valueOf(r.getStatusCode().value());
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }
}
