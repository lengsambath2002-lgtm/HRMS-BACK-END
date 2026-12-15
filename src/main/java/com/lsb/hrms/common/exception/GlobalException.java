package com.lsb.hrms.common.exception;

import com.lsb.hrms.common.response.ApiResponse;
import com.lsb.hrms.common.storage.StorageFileNotFoundException;
import com.lsb.hrms.common.storage.UploadRejectedException;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import org.apache.coyote.BadRequestException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.LocalDateTime;
import java.util.Objects;

@ControllerAdvice
public class GlobalException extends ResponseEntityExceptionHandler {



    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String errorMessage = Objects.requireNonNull(ex.getFieldError()).getDefaultMessage();
        ApiResponse<Object> response = ApiResponse.<Object>builder()
                .status(false)
                .statusCode(status.value())
                .message(errorMessage)
                .date(LocalDateTime.now())
                .build();
        return new ResponseEntity<>(response, status);
    }

    /**
     * Every other error Spring raises itself (a value in the wrong format, a missing parameter, an unreadable body,
     * an unknown path, a wrong method) gets the same {status, statusCode, message} shape as our own errors, with a plain
     * message instead of Spring's text ("Failed to convert 'userId' with value: 'abc'").
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        String message;
        if (ex instanceof org.springframework.beans.TypeMismatchException t) {
            String name = t.getPropertyName() != null ? t.getPropertyName()
                    : ex instanceof org.springframework.web.method.annotation.MethodArgumentTypeMismatchException m ? m.getName() : "value";
            message = "The " + name + " is not valid.";
        } else if (ex instanceof org.springframework.web.bind.MissingServletRequestParameterException m) {
            message = "The " + m.getParameterName() + " is required.";
        } else if (ex instanceof org.springframework.web.bind.MissingPathVariableException m) {
            message = "The " + m.getVariableName() + " is required.";
        } else if (ex instanceof org.springframework.http.converter.HttpMessageNotReadableException) {
            message = "The request could not be read. Check the data you sent.";
        } else if (ex instanceof org.springframework.web.servlet.resource.NoResourceFoundException) {
            message = "Not found.";
        } else if (ex instanceof org.springframework.web.HttpRequestMethodNotSupportedException) {
            message = "This action is not allowed here.";
        } else if (ex instanceof org.springframework.web.HttpMediaTypeNotSupportedException) {
            message = "This type of content is not supported.";
        } else {
            HttpStatus known = HttpStatus.resolve(status.value());
            message = known != null ? known.getReasonPhrase() + "." : "Something went wrong.";
        }
        ApiResponse<Object> response = ApiResponse.<Object>builder()
                .status(false)
                .statusCode(status.value())
                .message(message)
                .date(LocalDateTime.now())
                .build();
        HttpHeaders out = new HttpHeaders();
        if (headers != null) out.putAll(headers);
        out.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(response, out, status);
    }

    /** Body over spring.servlet.multipart.max-file-size / max-request-size: a clean 413 instead of a problem document. */
    @Override
    protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex, HttpHeaders headers,
                                                                          HttpStatusCode status, WebRequest request) {
        ApiResponse<Object> response = ApiResponse.<Object>builder()
                .status(false)
                .statusCode(HttpStatus.PAYLOAD_TOO_LARGE.value())
                .message("Upload is too large.")
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(response);
    }

    /** Upload refused before storing: too large (413), or bad filename / file type (400). */
    @ExceptionHandler(UploadRejectedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUploadRejected(UploadRejectedException e) {
        return ResponseEntity.status(e.getStatus()).body(ApiResponse.<Void>builder()
                .status(false)
                .statusCode(e.getStatus().value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build());
    }

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthException(AuthException exception) {
        return ResponseEntity.status(exception.getStatus()).body(ApiResponse.<Void>builder()
                .status(false)
                .statusCode(exception.getStatus().value())
                .message(exception.getMessage())
                .date(LocalDateTime.now())
                .build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ApiResponse<Void>> handleIllegalException(IllegalArgumentException exception){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.BAD_REQUEST.value())
                .message(exception.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }
    @ExceptionHandler(ForbiddenException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ResponseEntity<ApiResponse<Void>> handleForbiddenException(ForbiddenException exception){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.FORBIDDEN.value())
                .message(exception.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
    }

    @ExceptionHandler(InternalServerErrorException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ResponseEntity<ApiResponse<Void>> handleInternalServerErrorException(InternalServerErrorException exception){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .message(exception.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    @ExceptionHandler(NotFoundExceptionClass.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ResponseEntity<ApiResponse<Void>> handleNotFoundExceptionClass(NotFoundExceptionClass exceptionClass){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.NOT_FOUND.value())
                .message(exceptionClass.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }
    @ExceptionHandler(NullPointerExceptionClass.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ApiResponse<Void>> handleNullPointerExceptionClass(NullPointerExceptionClass exceptionClass) {
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.BAD_REQUEST.value())
                .message(exceptionClass.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(RequestIncorrectException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ApiResponse<Void>> requestIncorrectException(RequestIncorrectException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.BAD_REQUEST.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(EntityExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ResponseEntity<ApiResponse<Void>> handleEntityExistsException(EntityExistsException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.CONFLICT.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler(EntityNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ResponseEntity<ApiResponse<Void>> handleEntityNotFoundException(EntityNotFoundException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.NOT_FOUND.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(StorageFileNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ResponseEntity<ApiResponse<Void>> handleStorageFileNotFoundException(StorageFileNotFoundException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.NOT_FOUND.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(BadRequestException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ApiResponse<Void>> handleBadRequestException(BadRequestException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.BAD_REQUEST.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(com.lsb.hrms.common.exception.DeviceConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ResponseEntity<ApiResponse<Void>> handleDeviceConflictException(com.lsb.hrms.common.exception.DeviceConflictException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.CONFLICT.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
    }

    @ExceptionHandler(BadRequestExceptionClass.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ResponseEntity<ApiResponse<Void>> handleBadRequestExceptionClass(BadRequestExceptionClass e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.BAD_REQUEST.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
    }

    @ExceptionHandler(RuntimeException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ResponseEntity<ApiResponse<Void>> handleRuntimeException(RuntimeException e){
        ApiResponse<Void> response = ApiResponse.<Void>builder()
                .status(false)
                .statusCode(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .message(e.getMessage())
                .date(LocalDateTime.now())
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
