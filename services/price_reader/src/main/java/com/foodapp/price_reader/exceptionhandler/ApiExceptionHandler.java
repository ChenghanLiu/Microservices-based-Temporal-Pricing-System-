package com.foodapp.price_reader.exceptionhandler;

import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import java.time.format.DateTimeParseException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

// @RestControllerAdvice is a global setting by default
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ConstraintViolationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> handleConstraintViolation(ConstraintViolationException exception) {
        return Map.of(
                "error", "validation_error",
                "details", exception.getConstraintViolations().stream()
                        .map(v -> Map.of(
                                "field", v.getPropertyPath().toString(),
                                "message", v.getMessage()))
                        .toList()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception) {
        return Map.of(
                "error", "validation_error",
                "details", exception.getBindingResult().getFieldErrors().stream()
                        .map(fe -> Map.of(
                                "field", fe.getField(),
                                "message", Objects.requireNonNull(fe.getDefaultMessage())))
                        .toList()
        );
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeParseException.class, HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> handleIllegalArgument(Exception exception) {
        return Map.of(
                "error", "bad_request",
                "details", "Invalid request: check fields, amounts and ISO-8601 timestamps"
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> handleMethodArgumentTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return Map.of(
                "error", "type_mismatch",
                "details", "Invalid request: check fields, amounts and ISO-8601 timestamps"
        );
    }

    @ExceptionHandler(NoSuchElementException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, Object> handleNoSuchElement(NoSuchElementException exception) {
        return Map.of(
                "error", "not_found",
                "message", exception.getMessage()
        );
    }

    @ExceptionHandler({DataIntegrityViolationException.class, IncorrectResultSizeDataAccessException.class})
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, Object> handleConflict(Exception exception) {
        return Map.of("error", "conflict", "message", "Conflicting price intervals; use a complete price key for lookups");
    }

}
