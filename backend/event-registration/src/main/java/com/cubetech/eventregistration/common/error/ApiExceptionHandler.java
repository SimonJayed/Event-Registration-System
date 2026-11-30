package com.cubetech.eventregistration.common.error;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.validation.ConstraintViolationException;

@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<?> handleApiException(ApiException exception) {
		if ("TICKET_NOT_FOUND".equals(exception.getCode())) {
			return ResponseEntity.status(exception.getStatus())
					.body(new TicketNotFoundResponse(exception.getMessage()));
		}

		return ResponseEntity.status(exception.getStatus())
				.body(error(exception.getStatus(), exception.getCode(), exception.getMessage(), Map.of()));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiErrorResponse> handleValidationException(MethodArgumentNotValidException exception) {
		Map<String, String> fieldErrors = new LinkedHashMap<>();
		for (ObjectError error : exception.getBindingResult().getAllErrors()) {
			String field = error instanceof FieldError fieldError ? fieldError.getField() : "request";
			fieldErrors.putIfAbsent(field, error.getDefaultMessage());
		}
		return ResponseEntity.badRequest()
				.body(error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
						"Please correct the highlighted fields.", fieldErrors));
	}

	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException exception) {
		Map<String, String> fieldErrors = new LinkedHashMap<>();
		exception.getConstraintViolations().forEach(violation ->
				fieldErrors.putIfAbsent(violation.getPropertyPath().toString(), violation.getMessage()));
		return ResponseEntity.badRequest()
				.body(error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
						"Please correct the highlighted fields.", fieldErrors));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiErrorResponse> handleUnreadableRequest() {
		return ResponseEntity.badRequest()
				.body(error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Request body is invalid.", Map.of()));
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ApiErrorResponse> handleDataConflict(DataIntegrityViolationException exception) {
		Throwable rootCause = exception.getMostSpecificCause();
		String sqlState = rootCause instanceof SQLException sqlException
				? sqlException.getSQLState()
				: "unavailable";
		LOGGER.warn(
				"A public API request violated a database constraint "
						+ "(exceptionType={}, rootCauseType={}, sqlState={}).",
				exception.getClass().getSimpleName(),
				rootCause.getClass().getSimpleName(),
				sqlState);
		return ResponseEntity.status(HttpStatus.CONFLICT)
				.body(error(HttpStatus.CONFLICT, "DATA_CONFLICT",
						"The request conflicts with existing data.", Map.of()));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception exception) {
		SQLException sqlException = findSqlException(exception);
		if (sqlException == null) {
			LOGGER.error("Unexpected error while handling an API request.", exception);
		} else {
			LOGGER.error(
					"Unexpected database error while handling an API request "
							+ "(exceptionType={}, sqlExceptionType={}, sqlState={}).",
					exception.getClass().getSimpleName(),
					sqlException.getClass().getSimpleName(),
					sqlException.getSQLState());
		}
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(error(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
						"An unexpected error occurred.", Map.of()));
	}

	private static SQLException findSqlException(Throwable exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sqlException) {
				return sqlException;
			}
		}
		return null;
	}

	private static ApiErrorResponse error(
			HttpStatus status,
			String code,
			String message,
			Map<String, String> fieldErrors) {
		return new ApiErrorResponse(status.value(), code, message, fieldErrors);
	}
}
