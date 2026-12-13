package com.kosign.bizweb_lms.common.exception;

import com.kosign.bizweb_lms.common.response.ApiResponse;
import com.kosign.bizweb_lms.common.storage.StorageFileNotFoundException;
import jakarta.persistence.EntityExistsException;
import jakarta.persistence.EntityNotFoundException;
import org.apache.coyote.BadRequestException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.context.request.WebRequest;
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

    @ExceptionHandler(com.kosign.bizweb_lms.common.exception.DeviceConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ResponseEntity<ApiResponse<Void>> handleDeviceConflictException(com.kosign.bizweb_lms.common.exception.DeviceConflictException e){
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
