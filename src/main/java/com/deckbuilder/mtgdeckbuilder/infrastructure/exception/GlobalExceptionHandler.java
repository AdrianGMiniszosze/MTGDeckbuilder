package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import com.deckbuilder.mtgdeckbuilder.infrastructure.observability.RequestIdFilter;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.TypeMismatchException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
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
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final Map<Class<? extends DomainException>, ErrorSpec> DOMAIN_ERRORS = Map.ofEntries(
			Map.entry(AccountDisabledException.class, spec(HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", false, true)),
			Map.entry(CardNotFoundException.class, spec(HttpStatus.NOT_FOUND, "CARD_NOT_FOUND", "Card not found")),
			Map.entry(CanonicalCardTagAssignmentNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CANONICAL_CARD_TAG_ASSIGNMENT_NOT_FOUND",
							"Canonical card tag assignment not found")),
			Map.entry(CanonicalCardTagConflictException.class,
					spec(HttpStatus.CONFLICT, "CANONICAL_CARD_TAG_CONFLICT", "Canonical card tag already exists")),
			Map.entry(CanonicalCardTagKeyConflictException.class,
					spec(HttpStatus.CONFLICT, "CANONICAL_CARD_TAG_KEY_EXISTS", "Canonical card tag key already exists")),
			Map.entry(CanonicalCardTagNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CANONICAL_CARD_TAG_NOT_FOUND", "Canonical card tag not found")),
			Map.entry(CanonicalCardTagProposalNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CANONICAL_CARD_TAG_PROPOSAL_NOT_FOUND",
							"Canonical card tag proposal not found")),
			Map.entry(CardTagNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "CARD_TAG_NOT_FOUND", "Card tag not found")),
			Map.entry(CollectionEntryNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "COLLECTION_ENTRY_NOT_FOUND", true, false,
							"Collection entry not found")),
			Map.entry(CollectionQuantityLimitException.class,
					spec(HttpStatus.BAD_REQUEST, "COLLECTION_QUANTITY_LIMIT", true, false,
							"Collection quantity limit exceeded")),
			Map.entry(DeckImportHasUnresolvedException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_HAS_UNRESOLVED", true, false,
							"Import has unresolved issues; nothing was changed")),
			Map.entry(DeckNotFoundException.class, spec(HttpStatus.NOT_FOUND, "DECK_NOT_FOUND", "Deck not found")),
			Map.entry(ImportUrlFetchFailedException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_FETCH_FAILED", "Could not fetch external deck")),
			Map.entry(ImportUrlInvalidContentException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_INVALID_CONTENT", "External deck content is invalid")),
			Map.entry(ImportUrlTooLargeException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_TOO_LARGE", "External deck response is too large")),
			Map.entry(ImportUrlUnsupportedException.class,
					spec(HttpStatus.BAD_REQUEST, "IMPORT_URL_UNSUPPORTED", "External deck format is not supported")),
			Map.entry(InvalidImportUrlException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_IMPORT_URL", "The supplied URL is invalid")),
			Map.entry(InvalidShareLinkDataException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_SHARE_LINK_DATA", "Share link data is invalid")),
			Map.entry(ShareLinkNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "SHARE_LINK_NOT_FOUND", true, false)),
			Map.entry(TaggerMappingConflictException.class,
					spec(HttpStatus.CONFLICT, "TAGGER_MAPPING_CONFLICT",
							"A concurrent Tagger mapping already exists")),
			Map.entry(TaggerMappingNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGER_MAPPING_NOT_FOUND")),
			Map.entry(TaggerVersionNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGER_VERSION_NOT_FOUND",
							"Tagger import version not found or incomplete")),
			Map.entry(TaggingRecommendationNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAG_RECOMMENDATION_NOT_FOUND", "Tag recommendation not found")),
			Map.entry(TaggingReviewConflictException.class,
					spec(HttpStatus.CONFLICT, "TAGGING_REVIEW_CONFLICT", "Tagging review conflicts with current state")),
			Map.entry(TaggingRunNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGING_RUN_NOT_FOUND", "Tagging run not found")),
			Map.entry(TaggerTagNotFoundException.class,
					spec(HttpStatus.NOT_FOUND, "TAGGER_TAG_NOT_FOUND",
							"Tagger tag not found in the requested import version")),
			Map.entry(DeckTooLargeException.class,
					spec(HttpStatus.BAD_REQUEST, "DECK_TOO_LARGE", "Deck exceeds the supported size")),
			Map.entry(DuplicateCardException.class,
					spec(HttpStatus.BAD_REQUEST, "DUPLICATE_CARD_LIMIT_EXCEEDED", "Card exceeds the copy limit")),
			Map.entry(DuplicateCardTagException.class,
					spec(HttpStatus.CONFLICT, "CARD_TAG_EXISTS", "Card already has this tag")),
			Map.entry(DuplicateUserException.class,
					spec(HttpStatus.CONFLICT, "USER_ALREADY_EXISTS", "A user with that username or email already exists")),
			Map.entry(EmailNotVerifiedException.class, spec(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", false, true)),
			Map.entry(FolderNameConflictException.class,
					spec(HttpStatus.CONFLICT, "FOLDER_NAME_CONFLICT", "A folder with that name already exists")),
			Map.entry(FolderNotEmptyException.class,
					spec(HttpStatus.CONFLICT, "FOLDER_NOT_EMPTY", "Folder is not empty")),
			Map.entry(FolderNotFoundException.class, spec(HttpStatus.NOT_FOUND, "FOLDER_NOT_FOUND", "Folder not found")),
			Map.entry(FormatNotFoundException.class, spec(HttpStatus.NOT_FOUND, "FORMAT_NOT_FOUND", "Format not found")),
			Map.entry(FormatViolationException.class,
					spec(HttpStatus.BAD_REQUEST, "FORMAT_VIOLATION", "Card is not valid for this format")),
			Map.entry(InvalidAccountActionTokenException.class, spec(HttpStatus.BAD_REQUEST, "INVALID_ACTION_TOKEN")),
			Map.entry(InvalidCanonicalCardTagException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_CANONICAL_CARD_TAG", "Canonical card tag data is invalid")),
			Map.entry(InvalidCardTagException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_CARD_TAG",
							"Card tag data is invalid; check tag_id, weight or confidence")),
			Map.entry(InvalidCollectionDataException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_COLLECTION_DATA", true, false, "Collection data is invalid")),
			Map.entry(InvalidCredentialsException.class, spec(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS")),
			Map.entry(InvalidCurrentPasswordException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", true, false)),
			Map.entry(InvalidDeckCompositionException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_DECK_COMPOSITION", "Deck composition is invalid")),
			Map.entry(InvalidFolderDataException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_FOLDER_DATA", "Folder data is invalid")),
			Map.entry(InvalidImportTextException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_IMPORT_TEXT", "Import text is invalid")),
			Map.entry(InvalidQueryParameterException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_PARAMETER", "A query parameter is invalid")),
			Map.entry(InvalidRefreshTokenException.class,
					spec(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", false, true)),
			Map.entry(InvalidUserDataException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_USER_DATA", "User data is invalid")),
			Map.entry(LastAdminCannotBeDeletedException.class,
					spec(HttpStatus.CONFLICT, "LAST_ADMIN_CANNOT_BE_DELETED", "Cannot delete the last administrator")),
			Map.entry(InvalidTaggingReviewRequestException.class,
					spec(HttpStatus.BAD_REQUEST, "INVALID_TAGGING_REVIEW_REQUEST",
							"Tagging review request is invalid")),
			Map.entry(SetNotFoundException.class, spec(HttpStatus.NOT_FOUND, "SET_NOT_FOUND", "Set not found")),
			Map.entry(StaleDeckVersionException.class,
					spec(HttpStatus.CONFLICT, "STALE_DECK_VERSION", "Deck version is stale")),
			Map.entry(TagNotFoundException.class, spec(HttpStatus.NOT_FOUND, "TAG_NOT_FOUND", "Tag not found")),
			Map.entry(UnauthenticatedException.class, spec(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED")),
			Map.entry(UserNotFoundException.class, spec(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found")));

	private final RefreshCookieService refreshCookieService;

	@ExceptionHandler(DomainException.class)
	public ResponseEntity<ErrorResponse> handleDomainException(DomainException ex, HttpServletRequest request) {
		final ErrorSpec spec = DOMAIN_ERRORS.get(ex.getClass());
		if (spec == null) {
			return handleGenericException(ex, request);
		}
		log.warn("Domain error: {}", spec.code());

		final HttpHeaders headers = spec.clearRefreshCookie() ? refreshFailureHeaders(request) : new HttpHeaders();
		if (spec.noStore()) {
			headers.setCacheControl(CacheControl.noStore());
		}
		final String message = spec.publicMessage() == null ? ex.getMessage() : spec.publicMessage();
		final ErrorResponse error = ErrorResponse.builder().success(false).message(message)
				.error(spec.code()).status(spec.status().value()).path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(spec.status()).headers(headers).body(error);
	}

	public ResponseEntity<ErrorResponse> handleNoResourceFound(NoResourceFoundException ex,
			HttpServletRequest request) {
		final ErrorResponse error = ErrorResponse.builder().success(false).message("Resource not found")
				.error("NOT_FOUND").status(HttpStatus.NOT_FOUND.value())
				.path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
	}

	/**
	 * Handle publishing attempts on decks with blocking issues.
	 */
	@ExceptionHandler(DeckNotLegalException.class)
	public ResponseEntity<ErrorResponse> handleDeckNotLegal(DeckNotLegalException ex, HttpServletRequest request) {
		log.warn("Deck validation failed");

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("Deck cannot be published because it has blocking issues")
				.error("DECK_NOT_LEGAL").status(HttpStatus.CONFLICT.value())
				.path(ErrorResponse.safePath(request.getRequestURI()))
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
		log.warn("Forbidden operation");

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("You are not allowed to perform this operation").error("FORBIDDEN")
				.status(HttpStatus.FORBIDDEN.value()).path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now())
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
				.path(ErrorResponse.safePath(request.getRequestURI())).timestamp(LocalDateTime.now()).build();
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
				.path(ErrorResponse.safePath(request.getRequestURI())).timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
	}

	@ExceptionHandler(RequestBodyTooLargeException.class)
	public ResponseEntity<ErrorResponse> handleRequestBodyTooLarge(RequestBodyTooLargeException ex,
			HttpServletRequest request) {
		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("Request body exceeds the configured size limit").error("REQUEST_BODY_TOO_LARGE")
				.status(HttpStatus.PAYLOAD_TOO_LARGE.value()).path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(error);
	}

	/**
	 * Handle unreadable bodies, including missing required fields enforced by the
	 * generated DTOs.
	 */
	public ResponseEntity<ErrorResponse> handleUnreadableBody(HttpMessageNotReadableException ex,
			HttpServletRequest request) {
		log.warn("Unreadable request body");

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("Request body is missing or invalid")
				.error("INVALID_REQUEST_BODY").status(HttpStatus.BAD_REQUEST.value())
				.path(ErrorResponse.safePath(request.getRequestURI())).timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
	}

	/**
	 * Handle validation errors from @Valid annotations.
	 */
	public ResponseEntity<ErrorResponse> handleValidationErrors(MethodArgumentNotValidException ex,
			HttpServletRequest request) {
		log.warn("Validation failed: {} errors", ex.getBindingResult().getErrorCount());

		final List<ErrorResponse.ValidationError> validationErrors = new ArrayList<>();
		for (final FieldError error : ex.getBindingResult().getFieldErrors()) {
			validationErrors.add(ErrorResponse.ValidationError.builder().field(error.getField())
					.message(error.getDefaultMessage()).build());
		}

		final boolean collectionRequest = isCollectionRequest(request);
		final String errorCode = collectionRequest ? "INVALID_COLLECTION_DATA"
				: isDeckImportRequest(request) ? "INVALID_IMPORT_TEXT" : "VALIDATION_ERROR";
		final ErrorResponse error = ErrorResponse.builder().success(false).message("Validation failed")
				.error(errorCode)
				.status(HttpStatus.BAD_REQUEST.value()).path(ErrorResponse.safePath(request.getRequestURI()))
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
		log.warn("Constraint violation");

		final List<ErrorResponse.ValidationError> validationErrors = new ArrayList<>();
		ex.getConstraintViolations().forEach(violation -> {
			validationErrors.add(ErrorResponse.ValidationError.builder().field(violation.getPropertyPath().toString())
					.message(violation.getMessage()).build());
		});

		final ErrorResponse error = ErrorResponse.builder().success(false).message("Constraint violation")
				.error("CONSTRAINT_VIOLATION").status(HttpStatus.BAD_REQUEST.value())
				.path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now()).validationErrors(validationErrors).build();

		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
	}

	/**
	 * Handle data integrity violations (foreign key, unique constraints, etc.).
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex,
			HttpServletRequest request) {
		log.error("Data integrity violation; requestId={} exception={} trace={}",
				MDC.get(RequestIdFilter.MDC_KEY), ex.getClass().getName(), sanitizedStackTrace(ex));

		String message = "Data integrity violation occurred";
		if (ex.getMessage() != null) {
			if (ex.getMessage().contains("duplicate key")) {
				message = "A record with this unique identifier already exists";
			} else if (ex.getMessage().contains("foreign key")) {
				message = "Referenced entity does not exist";
			}
		}

		final ErrorResponse error = ErrorResponse.builder().success(false).message(message)
				.error("DATA_INTEGRITY_VIOLATION").status(HttpStatus.CONFLICT.value())
				.path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
	}

	/**
	 * Handle method argument type mismatch (e.g., passing string where integer
	 * expected).
	 */
	public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
			HttpServletRequest request) {
		log.warn("Type mismatch: parameter '{}' expected type '{}'", ex.getName(), ex.getRequiredType());

		final String message = String.format("Invalid value for parameter '%s'. Expected type: %s", ex.getName(),
				ex.getRequiredType() != null ? ex.getRequiredType().getSimpleName() : "unknown");

		final ErrorResponse error = ErrorResponse.builder().success(false).message(message)
				.error("INVALID_PARAMETER_TYPE").status(HttpStatus.BAD_REQUEST.value())
				.path(ErrorResponse.safePath(request.getRequestURI()))
				.timestamp(LocalDateTime.now()).build();

		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
	}

	@Override
	protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return handleExceptionInternal(ex, null, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return handleExceptionInternal(ex, null, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return asObject(this.handleUnreadableBody(ex, servletRequest(request)));
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return asObject(this.handleValidationErrors(ex, servletRequest(request)));
	}

	@Override
	protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return asObject(this.handleNoResourceFound(ex, servletRequest(request)));
	}

	@Override
	protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		if (ex instanceof MethodArgumentTypeMismatchException argumentTypeMismatch) {
			return asObject(this.handleTypeMismatch(argumentTypeMismatch, servletRequest(request)));
		}
		return handleExceptionInternal(ex, null, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		final String code = mvcErrorCode(ex, status);
		final String message = mvcErrorMessage(code);
		final HttpServletRequest servletRequest = servletRequest(request);
		final ErrorResponse error = ErrorResponse.builder().success(false).error(code).message(message)
				.status(status.value())
				.path(ErrorResponse.safePath(servletRequest != null ? servletRequest.getRequestURI() : null))
				.timestamp(LocalDateTime.now()).build();
		return ResponseEntity.status(status).headers(headers).body(error);
	}

	private static ResponseEntity<Object> asObject(ResponseEntity<ErrorResponse> response) {
		return ResponseEntity.status(response.getStatusCode()).headers(response.getHeaders()).body(response.getBody());
	}

	private static HttpServletRequest servletRequest(WebRequest request) {
		return request instanceof ServletWebRequest servletWebRequest ? servletWebRequest.getRequest() : null;
	}

	private static String sanitizedStackTrace(Throwable error) {
		final StringBuilder trace = new StringBuilder();
		Throwable current = error;
		while (current != null) {
			if (trace.length() > 0) {
				trace.append("\nCaused by: ");
			}
			trace.append(current.getClass().getName());
			for (final StackTraceElement element : current.getStackTrace()) {
				trace.append("\n\tat ").append(element);
			}
			current = current.getCause();
		}
		return trace.toString();
	}

	private static String mvcErrorCode(Exception ex, HttpStatusCode status) {
		if (ex instanceof HttpRequestMethodNotSupportedException) {
			return "METHOD_NOT_ALLOWED";
		}
		if (ex instanceof HttpMediaTypeNotSupportedException) {
			return "UNSUPPORTED_MEDIA_TYPE";
		}
		if (ex instanceof org.springframework.web.HttpMediaTypeNotAcceptableException) {
			return "NOT_ACCEPTABLE";
		}
		if (ex instanceof org.springframework.web.bind.MissingServletRequestParameterException) {
			return "MISSING_REQUEST_PARAMETER";
		}
		if (ex instanceof org.springframework.web.multipart.support.MissingServletRequestPartException) {
			return "MISSING_REQUEST_PART";
		}
		if (ex instanceof HttpMessageNotReadableException) {
			return "INVALID_REQUEST_BODY";
		}
		if (ex instanceof MethodArgumentNotValidException || ex instanceof HandlerMethodValidationException) {
			return status.is4xxClientError() ? "VALIDATION_ERROR" : "INTERNAL_SERVER_ERROR";
		}
		if (ex instanceof MethodArgumentTypeMismatchException || ex instanceof TypeMismatchException) {
			return "INVALID_PARAMETER_TYPE";
		}
		if (ex instanceof NoHandlerFoundException || ex instanceof NoResourceFoundException) {
			return "NOT_FOUND";
		}
		return switch (status.value()) {
			case 400 -> "BAD_REQUEST";
			case 404 -> "NOT_FOUND";
			case 405 -> "METHOD_NOT_ALLOWED";
			case 406 -> "NOT_ACCEPTABLE";
			case 415 -> "UNSUPPORTED_MEDIA_TYPE";
			default -> status.is5xxServerError() ? "INTERNAL_SERVER_ERROR" : "HTTP_ERROR";
		};
	}

	private static String mvcErrorMessage(String code) {
		return switch (code) {
			case "MISSING_REQUEST_PARAMETER" -> "A required request parameter is missing";
			case "MISSING_REQUEST_PART" -> "A required request part is missing";
			case "METHOD_NOT_ALLOWED" -> "HTTP method is not supported for this resource";
			case "UNSUPPORTED_MEDIA_TYPE" -> "Request media type is not supported";
			case "NOT_ACCEPTABLE" -> "Requested response media type is not supported";
			case "NOT_FOUND" -> "Resource not found";
			case "INVALID_REQUEST_BODY" -> "Request body is missing or invalid";
			case "VALIDATION_ERROR" -> "Validation failed";
			case "INVALID_PARAMETER_TYPE" -> "A request parameter has an invalid value";
			case "INTERNAL_SERVER_ERROR" -> "An unexpected error occurred. Please try again later.";
			default -> "Request could not be processed";
		};
	}

	/**
	 * Catch-all handler for unexpected exceptions.
	 */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
		log.error("Unexpected error occurred; requestId={} exception={} trace={}",
				MDC.get(RequestIdFilter.MDC_KEY), ex.getClass().getName(), sanitizedStackTrace(ex));

		final ErrorResponse error = ErrorResponse.builder().success(false)
				.message("An unexpected error occurred. Please try again later.").error("INTERNAL_SERVER_ERROR")
				.status(HttpStatus.INTERNAL_SERVER_ERROR.value()).path(ErrorResponse.safePath(request.getRequestURI()))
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

	private static boolean isDeckImportRequest(HttpServletRequest request) {
		final String uri = request.getRequestURI();
		return uri != null && uri.startsWith("/decks/") && uri.endsWith("/import");
	}

	private static ErrorSpec spec(HttpStatus status, String code) {
		return new ErrorSpec(status, code, false, false, null);
	}

	private static ErrorSpec spec(HttpStatus status, String code, String publicMessage) {
		return new ErrorSpec(status, code, false, false, publicMessage);
	}

	private static ErrorSpec spec(HttpStatus status, String code, boolean noStore, boolean clearRefreshCookie) {
		return new ErrorSpec(status, code, noStore, clearRefreshCookie, null);
	}

	private static ErrorSpec spec(HttpStatus status, String code, boolean noStore, boolean clearRefreshCookie,
			String publicMessage) {
		return new ErrorSpec(status, code, noStore, clearRefreshCookie, publicMessage);
	}

	private record ErrorSpec(HttpStatus status, String code, boolean noStore, boolean clearRefreshCookie,
			String publicMessage) {
	}
}
