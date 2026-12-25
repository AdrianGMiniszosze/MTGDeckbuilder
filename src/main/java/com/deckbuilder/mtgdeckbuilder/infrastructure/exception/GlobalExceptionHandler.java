package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Global exception handler for consistent error responses across the API.
 *
 * <p>
 * Plain domain failures share one handler and a status/code map. The cases that
 * need extra headers, a different body or a non-domain type keep their own
 * handler.
 */
@RestControllerAdvice
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final Map<Class<? extends DomainException>, ErrorSpec> DOMAIN_ERRORS = Map.ofEntries(
			Map.entry(AccountDisabledException.class, spec(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", false, true)),
			Map.entry(CardNotFoundException.class, spec(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND")),
			Map.entry(CanonicalCardTagAssignmentNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CANONICAL_CARD_TAG_ASSIGNMENT_NOT_FOUND")),
			Map.entry(CanonicalCardTagConflictException.class,
					spec(HttpStatus.CONFLICT, "CANONICAL_CARD_TAG_CONFLICT")),
			Map.entry(CanonicalCardTagKeyConflictException.class,
					spec(HttpStatus.CONFLICT, "CANONICAL_CARD_TAG_KEY_EXISTS")),
			Map.entry(CanonicalCardTagNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CANONICAL_CARD_TAG_NOT_FOUND")),
			Map.entry(CanonicalCardTagProposalNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CANONICAL_CARD_TAG_PROPOSAL_NOT_FOUND")),
			Map.entry(CardTagNotFoundException.class, spec(HttpStatus.NOT_FOUND, "CARD_TAG_NOT_FOUND")),
			Map.entry(CollectionEntryNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "COLLECTION_ENTRY_NOT_FOUND", true, false)),
			Map.entry(CollectionQuantityLimitException.class,
					spec(HttpStatus.BAD_REQUEST, "COLLECTION_QUANTITY_LIMIT", true, false)),
			Map.entry(DeckImportHasUnresolvedException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_HAS_UNRESOLVED", true, false)),
			Map.entry(DeckNotFoundException.class, spec(HttpStatus.NOT_FOUND, "DECK_NOT_FOUND")),
			Map.entry(ImportUrlFetchFailedException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_FETCH_FAILED")),
			Map.entry(ImportUrlInvalidContentException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_INVALID_CONTENT")),
			Map.entry(ImportUrlTooLargeException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_TOO_LARGE")),
			Map.entry(ImportUrlUnsupportedException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_UNSUPPORTED")),
			Map.entry(InvalidImportUrlException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_IMPORT_URL")),
			Map.entry(InvalidShareLinkDataException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_SHARE_LINK_DATA")),
			Map.entry(ShareLinkNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "SHARE_LINK_NOT_FOUND", true, false)),
			Map.entry(TaggerMappingNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGER_MAPPING_NOT_FOUND")),
			Map.entry(TaggingRecommendationNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAG_RECOMMENDATION_NOT_FOUND")),
			Map.entry(TaggingReviewConflictException.class,
					spec(HttpStatus.CONFLICT, "TAGGING_REVIEW_CONFLICT")),
			Map.entry(TaggingRunNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGING_RUN_NOT_FOUND")),
			Map.entry(TaggerTagNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGER_TAG_NOT_FOUND")),
			Map.entry(DeckTooLargeException.class, spec(HttpStatus.BAD_REQUEST, "DECK_TOO_LARGE")),
			Map.entry(DuplicateCardException.class,
					spec(HttpStatus.BAD_REQUEST, "DUPLICATE_CARD_LIMIT_EXCEEDED")),
			Map.entry(DuplicateCardTagException.class, spec(HttpStatus.CONFLICT, "CARD_TAG_EXISTS")),
			Map.entry(DuplicateUserException.class, spec(HttpStatus.CONFLICT, "USER_ALREADY_EXISTS")),
			Map.entry(EmailNotVerifiedException.class, spec(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", false, true)),
			Map.entry(FolderNameConflictException.class, spec(HttpStatus.CONFLICT, "FOLDER_NAME_CONFLICT")),
			Map.entry(FolderNotEmptyException.class, spec(HttpStatus.CONFLICT, "FOLDER_NOT_EMPTY")),
			Map.entry(FolderNotFoundException.class, spec(HttpStatus.NOT_FOUND, "FOLDER_NOT_FOUND")),
			Map.entry(FormatNotFoundException.class, spec(HttpStatus.NOT_FOUND, "FORMAT_NOT_FOUND")),
			Map.entry(FormatViolationException.class, spec(HttpStatus.BAD_REQUEST, "FORMAT_VIOLATION")),
			Map.entry(InvalidAccountActionTokenException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_ACTION_TOKEN")),
			Map.entry(InvalidCanonicalCardTagException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_CANONICAL_CARD_TAG")),
			Map.entry(InvalidCardTagException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_CARD_TAG")),
			Map.entry(InvalidCollectionDataException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_COLLECTION_DATA", true, false)),
			Map.entry(InvalidCredentialsException.class, spec(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS")),
			Map.entry(InvalidCurrentPasswordException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", true, false)),
			Map.entry(InvalidDeckCompositionException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_DECK_COMPOSITION")),
			Map.entry(InvalidFolderDataException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_FOLDER_DATA")),
			Map.entry(InvalidImportTextException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_IMPORT_TEXT")),
			Map.entry(InvalidQueryParameterException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER")),
			Map.entry(InvalidRefreshTokenException.class,
					spec(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", false, true)),
			Map.entry(InvalidUserDataException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_USER_DATA")),
			Map.entry(InvalidTaggingReviewRequestException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_TAGGING_REVIEW_REQUEST")),
			Map.entry(SetNotFoundException.class, spec(HttpStatus.NOT_FOUND, "SET_NOT_FOUND")),
			Map.entry(StaleDeckVersionException.class, spec(HttpStatus.CONFLICT, "STALE_DECK_VERSION")),
			Map.entry(TagNotFoundException.class, spec(HttpStatus.NOT_FOUND, "TAG_NOT_FOUND")),
			Map.entry(UnauthenticatedException.class, spec(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED")),
			Map.entry(UserNotFoundException.class, spec(HttpStatus.NOT_FOUND, "USER_NOT_FOUND")));

	private final RefreshCookieService refreshCookieService;

	@ExceptionHandler(DomainException.class)
	public ResponseEntity<ErrorResponse> handleDomainException(DomainException ex, HttpServletRequest request) {
		final ErrorSpec spec = DOMAIN_ERRORS.get(ex.getClass());
		if (spec == null) {
			return handleGenericException(ex, request);
		}
		log.warn("Domain error: {}", ex.getMessage());

		final HttpHeaders headers = spec.clearRefreshCookie() ? refreshFailureHeaders(request) : new HttpHeaders();
		if (spec.noStore()) {
			headers.setCacheControl(CacheControl.noStore());
		}
		final ErrorResponse error = ErrorResponse.builder().success(false).message(ex.getMessage())
				.error(spec.code()).status(spec.status().value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(spec.status()).headers(headers).body(error);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException ex,
			HttpServletRequest request) {
		final ErrorResponse error = ErrorResponse.builder().success(false).message("Resource not found")
				.error("NOT_FOUND").status(HttpStatus.NOT_FOUND.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
	}

	/**
	 * Handle publishing attempts on decks with blocking issues.
	 */
	@ExceptionHandler(DeckNotLegalException.class)
	public ResponseEntity<ErrorResponse> handleDeckNotLegal(DeckNotLegalException ex, HttpServletRequest request) {
		log.warn("Deck not legal: {}", ex.getMessage());

		final ErrorResponse error = ErrorResponse.builder().success(false).message(ex.getMessage())
				.error("DECK_NOT_LEGAL").status(HttpStatus.CONFLICT.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now())
				.issues(ex.getValidation().getIssues()).build();

		return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
	}

	/**
	 * Handle ownership and role failures.
	 */
	@ExceptionHandler({ ForbiddenOperationException.class,
			org.springframework.security.access.AccessDeniedException.class })
	public ResponseEntity<ErrorResponse> handleForbidden(Exception ex, HttpServletRequest request) {
		log.warn("Forbidden operation: {}", ex.getMessage());

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("You are not allowed to perform this operation").error("FORBIDDEN")
				.status(HttpStatus.FORBIDDEN.value()).path(request.getRequestURI()).timestamp(LocalDateTime.now())
				.build();

		return ResponseEntity.status(HttpStatus.FORBIDDEN).body(error);
	}

	/**
	 * Handle authentication throttling without logging client identifiers.
	 */
	@ExceptionHandler(RateLimitExceededException.class)
	public ResponseEntity<ErrorResponse> handleRateLimitExceeded(RateLimitExceededException ex,
			HttpServletRequest request) {
		final ErrorResponse error = ErrorResponse.builder().success(false).message(ex.getMessage())
				.error("RATE_LIMIT_EXCEEDED").status(HttpStatus.TOO_MANY_REQUESTS.value())
				.path(request.getRequestURI()).timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
				.header(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds())).body(error);
	}

	/**
	 * Fail closed if the shared throttle store cannot be consulted.
	 */
	@ExceptionHandler(RateLimitStoreUnavailableException.class)
	public ResponseEntity<ErrorResponse> handleRateLimitStoreUnavailable(RateLimitStoreUnavailableException ex,
			HttpServletRequest request) {
		log.error("Authentication rate-limit store unavailable");
		final ErrorResponse error = ErrorResponse.builder().success(false).message(ex.getMessage())
				.error("RATE_LIMIT_UNAVAILABLE").status(HttpStatus.SERVICE_UNAVAILABLE.value())
				.path(request.getRequestURI()).timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
	}

	/**
	 * Handle unreadable bodies, including missing required fields enforced by the
	 * generated DTOs.
	 */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex,
			HttpServletRequest request) {
		log.warn("Unreadable request body: {}", ex.getMostSpecificCause().getMessage());

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("Request body is missing or invalid")
				.error("INVALID_REQUEST_BODY").status(HttpStatus.BAD_REQUEST.value())
				.path(request.getRequestURI()).timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
	}

	/**
	 * Handle validation errors from @Valid annotations.
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidationErrors(MethodArgumentNotValidException ex,
			HttpServletRequest request) {
		log.warn("Validation failed: {} errors", ex.getBindingResult().getErrorCount());

		final List<ErrorResponse.ValidationError> validationErrors = new ArrayList<>();
		for (final FieldError error : ex.getBindingResult().getFieldErrors()) {
			validationErrors.add(ErrorResponse.ValidationError.builder().field(error.getField())
					.message(error.getDefaultMessage()).rejectedValue(error.getRejectedValue()).build());
		}

		final boolean collectionRequest = isCollectionRequest(request);
		final ErrorResponse error = ErrorResponse.builder().success(false).message("Validation failed")
				.error(collectionRequest ? "INVALID_COLLECTION_DATA" : "VALIDATION_ERROR")
				.status(HttpStatus.BAD_REQUEST.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).validationErrors(validationErrors).build();

		final ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.BAD_REQUEST);
		if (collectionRequest) {
			response.cacheControl(CacheControl.noStore());
		}
		return response.body(error);
	}

	/**
	 * Handle constraint violation exceptions (database-level).
	 */
	@ExceptionHandler(ConstraintViolationException.class)
	public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex,
			HttpServletRequest request) {
		log.warn("Constraint violation: {}", ex.getMessage());

		final List<ErrorResponse.ValidationError> validationErrors = new ArrayList<>();
		ex.getConstraintViolations().forEach(violation -> {
			validationErrors.add(ErrorResponse.ValidationError.builder().field(violation.getPropertyPath().toString())
					.message(violation.getMessage()).rejectedValue(violation.getInvalidValue()).build());
		});

		final ErrorResponse error = ErrorResponse.builder().success(false).message("Constraint violation")
				.error("CONSTRAINT_VIOLATION").status(HttpStatus.BAD_REQUEST.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).validationErrors(validationErrors).build();

		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
	}

	/**
	 * Handle data integrity violations (foreign key, unique constraints, etc.).
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex,
			HttpServletRequest request) {
		log.error("Data integrity violation", ex);

		String message = "Data integrity violation occurred";
		if (ex.getMessage() != null) {
			if (ex.getMessage().contains("duplicate key")) {
				message = "A record with this unique identifier already exists";
			} else if (ex.getMessage().contains("foreign key")) {
				message = "Referenced entity does not exist";
			}
		}

		final ErrorResponse error = ErrorResponse.builder().success(false).message(message)
				.error("DATA_INTEGRITY_VIOLATION").status(HttpStatus.CONFLICT.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
	}

	/**
	 * Handle method argument type mismatch (e.g., passing string where integer
	 * expected).
	 */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
			HttpServletRequest request) {
		log.warn("Type mismatch: parameter '{}' expected type '{}'", ex.getName(), ex.getRequiredType());

		final String message = String.format("Invalid value for parameter '%s'. Expected type: %s", ex.getName(),
				ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown");

		final ErrorResponse error = ErrorResponse.builder().success(false).message(message)
				.error("INVALID_PARAMETER_TYPE").status(HttpStatus.BAD_REQUEST.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
	}

	/**
	 * Catch-all handler for unexpected exceptions.
	 */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
		log.error("Unexpected error occurred", ex);

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("An unexpected error occurred. Please try again later.").error("INTERNAL_SERVER_ERROR")
				.status(HttpStatus.INTERNAL_SERVER_ERROR.value()).path(request.getRequestURI())
				.timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
	}

	/**
	 * A failed refresh must always discard the browser cookie, including replay
	 * and disabled/unverified accounts. Login failures keep any existing cookie.
	 */
	private HttpHeaders refreshFailureHeaders(HttpServletRequest request) {
		final HttpHeaders headers = new HttpHeaders();
		if (isRefreshRequest(request)) {
			headers.add(HttpHeaders.SET_COOKIE, this.refreshCookieService.clear().toString());
			headers.setCacheControl(CacheControl.noStore());
		}
		return headers;
	}

	private static boolean isRefreshRequest(HttpServletRequest request) {
		final String uri = request.getRequestURI();
		return uri != null && uri.endsWith("/auth/refresh");
	}

	private static boolean isCollectionRequest(HttpServletRequest request) {
		final String uri = request.getRequestURI();
		return uri != null && (uri.equals("/collection") || uri.startsWith("/collection/"));
	}

	private static ErrorSpec spec(HttpStatus status, String code) {
		return new ErrorSpec(status, code, false, false);
	}

	private static ErrorSpec spec(HttpStatus status, String code, boolean noStore, boolean clearRefreshCookie) {
		return new ErrorSpec(status, code, noStore, clearRefreshCookie);
	}

	private record ErrorSpec(HttpStatus status, String code, boolean noStore, boolean clearRefreshCookie) {
	}
}
