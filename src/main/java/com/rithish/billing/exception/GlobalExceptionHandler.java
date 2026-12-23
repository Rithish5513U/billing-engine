package com.rithish.billing.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<Map<String, Object>> handleApiException(ApiException ex) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", ex.getCode());
    body.put("message", ex.getMessage());
    body.put("timestamp", Instant.now().toString());
    return ResponseEntity.status(HttpStatus.valueOf(statusForCode(ex.getCode()))).body(body);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "VALIDATION_ERROR");
    StringBuilder sb = new StringBuilder();
    for (FieldError error : ex.getBindingResult().getFieldErrors()) {
      sb.append(error.getField()).append(": ").append(error.getDefaultMessage()).append("; ");
    }
    body.put("message", sb.toString().trim());
    body.put("timestamp", Instant.now().toString());
    return ResponseEntity.badRequest().body(body);
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "INVALID_ARGUMENT");
    body.put("message", ex.getMessage());
    body.put("timestamp", Instant.now().toString());
    return ResponseEntity.badRequest().body(body);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> handleGeneric(Exception ex) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "INTERNAL_SERVER_ERROR");
    body.put("message", ex.getMessage());
    body.put("timestamp", Instant.now().toString());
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
