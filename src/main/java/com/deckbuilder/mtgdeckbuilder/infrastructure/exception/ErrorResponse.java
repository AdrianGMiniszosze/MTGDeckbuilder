package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Standard error response format for API errors
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ErrorResponse {

	private static final String SHARED_DECK_PATH = "(/shared/decks/)[^/]+";

	private boolean success;
	private String message;
	private String error;
	private int status;
	private String path;
	private LocalDateTime timestamp;
	private List<ValidationError> validationErrors;
	private List<DeckIssue> issues;

	public static String safePath(String path) {
		return path == null ? null : path.replaceAll(SHARED_DECK_PATH, "$1{token}");
	}

	/**
	 * Validation error details for field-level errors
	 */
	@Data
	@Builder
	@NoArgsConstructor
	@AllArgsConstructor
	public static class ValidationError {
		private String field;
		private String message;
	}
}
