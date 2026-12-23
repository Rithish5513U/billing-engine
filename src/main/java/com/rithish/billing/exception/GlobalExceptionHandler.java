package com.rithish.billing.exception;

import com.rithish.billing.dto.ErrorResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
    ErrorResponse body = new ErrorResponse(ex.getCode(), ex.getMessage());
    return ResponseEntity.status(HttpStatus.valueOf(statusForCode(ex.getCode()))).body(body);
  }

  @ExceptionHandler(RateLimitExceededException.class)
  public ResponseEntity<ErrorResponse> handleRateLimit(RateLimitExceededException ex) {
    ErrorResponse body = new ErrorResponse("RATE_LIMITED", "Too many requests");
    HttpHeaders headers = new HttpHeaders();
    headers.add("Retry-After", String.valueOf(ex.getRetryAfterSeconds()));
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).headers(headers).body(body);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
    StringBuilder sb = new StringBuilder();
    for (FieldError error : ex.getBindingResult().getFieldErrors()) {
      sb.append(error.getField()).append(": ").append(error.getDefaultMessage()).append("; ");
    }
    ErrorResponse body = new ErrorResponse("VALIDATION_ERROR", sb.toString().trim());
    return ResponseEntity.badRequest().body(body);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
    ErrorResponse body = new ErrorResponse("INVALID_ARGUMENT", ex.getMessage());
    return ResponseEntity.badRequest().body(body);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
    ErrorResponse body = new ErrorResponse("INTERNAL_SERVER_ERROR", ex.getMessage());
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
  }

  private int statusForCode(String code) {
    return switch (code) {
      case "NOT_FOUND" -> 404;
      case "CONFLICT" -> 409;
      case "BAD_REQUEST" -> 400;
      case "UNAUTHORIZED" -> 401;
      case "FORBIDDEN" -> 403;
      default -> 500;
    };
  }
}
