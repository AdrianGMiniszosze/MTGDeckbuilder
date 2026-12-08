package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Global Exception Handler Tests")
class GlobalExceptionHandlerTest {

    private static final String PATH = "/api/test";

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(
            new RefreshCookieService(new RefreshCookieProperties(), new JwtProperties()));

    private static MockHttpServletRequest request() {
        return new MockHttpServletRequest("GET", PATH);
    }

    private static ErrorResponse body(ResponseEntity<ErrorResponse> response) {
        assertThat(response.getBody()).isNotNull();
        return response.getBody();
    }

    private static void assertMapped(ResponseEntity<ErrorResponse> response, HttpStatus status, String error) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        final ErrorResponse body = body(response);
        assertThat(body.isSuccess()).isFalse();
        assertThat(body.getError()).isEqualTo(error);
        assertThat(body.getStatus()).isEqualTo(status.value());
        assertThat(body.getPath()).isEqualTo(PATH);
        assertThat(body.getTimestamp()).isNotNull();
        assertThat(body.getMessage()).isNotBlank();
    }

    private static void assertError(ResponseEntity<ErrorResponse> response, HttpStatus status, String error) {
        assertThat(response.getStatusCode()).isEqualTo(status);
        final ErrorResponse body = body(response);
        assertThat(body.isSuccess()).isFalse();
        assertThat(body.getError()).isEqualTo(error);
        assertThat(body.getStatus()).isEqualTo(status.value());
        assertThat(body.getTimestamp()).isNotNull();
        assertThat(body.getMessage()).isNotBlank();
    }

    @ParameterizedTest(name = "{index}: {1} -> {2}")
    @MethodSource("simpleMappings")
    @DisplayName("Should map each domain exception to its HTTP status and error code")
    void shouldMapSimpleExceptions(BiFunction<GlobalExceptionHandler, HttpServletRequest,
            ResponseEntity<ErrorResponse>> call, HttpStatus status, String error) {
        assertMapped(call.apply(this.handler, request()), status, error);
    }

    static Stream<Arguments> simpleMappings() {
        return Stream.of(
                mapping((h, r) -> h.handleCardNotFound(new CardNotFoundException(7L), r), HttpStatus.NOT_FOUND,
                        "CARD_NOT_FOUND"),
                mapping((h, r) -> h.handleDeckNotFound(new DeckNotFoundException(7L), r), HttpStatus.NOT_FOUND,
                        "DECK_NOT_FOUND"),
                mapping((h, r) -> h.handleInvalidUserData(new InvalidUserDataException("hashed_password is required"), r),
                        HttpStatus.BAD_REQUEST, "INVALID_USER_DATA"),
                mapping((h, r) -> h.handleInvalidCurrentPassword(new InvalidCurrentPasswordException(), r),
                        HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD"),
                mapping((h, r) -> h.handleInvalidDeckComposition(new InvalidDeckCompositionException("bad section"), r),
                        HttpStatus.BAD_REQUEST, "INVALID_DECK_COMPOSITION"),
                mapping((h, r) -> h.handleDuplicateCard(new DuplicateCardException("Lightning Bolt", 5, 4), r),
                        HttpStatus.BAD_REQUEST, "DUPLICATE_CARD_LIMIT_EXCEEDED"),
                mapping((h, r) -> h.handleFormatViolation(
                        new FormatViolationException("Lightning Bolt", "Standard", "banned"), r),
                        HttpStatus.BAD_REQUEST, "FORMAT_VIOLATION"),
                mapping((h, r) -> h.handleUserNotFound(new UserNotFoundException(7L), r), HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND"),
                mapping((h, r) -> h.handleTagNotFound(new TagNotFoundException(7L), r), HttpStatus.NOT_FOUND,
                        "TAG_NOT_FOUND"),
                mapping((h, r) -> h.handleCardTagNotFound(new CardTagNotFoundException(7L, 9L), r),
                        HttpStatus.NOT_FOUND, "CARD_TAG_NOT_FOUND"),
                mapping((h, r) -> h.handleDuplicateCardTag(new DuplicateCardTagException(7L, 9L), r),
                        HttpStatus.CONFLICT, "CARD_TAG_EXISTS"),
                mapping((h, r) -> h.handleInvalidCardTag(
                        new InvalidCardTagException("confidence must be between 0 and 1"), r),
                        HttpStatus.BAD_REQUEST, "INVALID_CARD_TAG"),
                mapping((h, r) -> h.handleSetNotFound(new SetNotFoundException(7L), r), HttpStatus.NOT_FOUND,
                        "SET_NOT_FOUND"),
                mapping((h, r) -> h.handleFormatNotFound(new FormatNotFoundException(7L), r), HttpStatus.NOT_FOUND,
                        "FORMAT_NOT_FOUND"),
                mapping((h, r) -> h.handleInvalidCredentials(new InvalidCredentialsException(), r),
                        HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS"),
                mapping((h, r) -> h.handleInvalidRefreshToken(new InvalidRefreshTokenException(), r),
                        HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN"),
                mapping((h, r) -> h.handleAccountDisabled(new AccountDisabledException(), r), HttpStatus.FORBIDDEN,
                        "ACCOUNT_DISABLED"),
                mapping((h, r) -> h.handleEmailNotVerified(new EmailNotVerifiedException(), r), HttpStatus.FORBIDDEN,
                        "EMAIL_NOT_VERIFIED"),
                mapping((h, r) -> h.handleDuplicateUser(new DuplicateUserException("username", "johndoe"), r),
                        HttpStatus.CONFLICT, "USER_ALREADY_EXISTS"),
                mapping((h, r) -> h.handleUnauthenticated(new UnauthenticatedException(), r), HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED"),
                mapping((h, r) -> h.handleForbidden(new ForbiddenOperationException("not yours"), r),
                        HttpStatus.FORBIDDEN, "FORBIDDEN"),
                mapping((h, r) -> h.handleForbidden(new AccessDeniedException("nope"), r), HttpStatus.FORBIDDEN,
                        "FORBIDDEN"));
    }

    private static Arguments mapping(BiFunction<GlobalExceptionHandler, HttpServletRequest,
            ResponseEntity<ErrorResponse>> call, HttpStatus status, String error) {
        return Arguments.of(call, status, error);
    }

    @Test
    @DisplayName("Should map an illegal deck to 409 and expose its issues")
    void shouldMapDeckNotLegal() {
        // Given
        final DeckIssue issue = DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.DECK_TOO_SMALL)
                .message("Deck has 4 cards, minimum is 60").build();
        final DeckValidationResult validation = DeckValidationResult.builder().deckId(1L).issues(List.of(issue))
                .validationStatus(ValidationStatus.ILLEGAL).build();

        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleDeckNotLegal(
                new DeckNotLegalException(1L, validation), request());

        // Then
        assertMapped(response, HttpStatus.CONFLICT, "DECK_NOT_LEGAL");
        assertThat(body(response).getIssues()).containsExactly(issue);
    }

    @Test
    @DisplayName("Should map unreadable bodies to 400")
    void shouldMapUnreadableBody() {
        // Given
        final HttpMessageNotReadableException ex = new HttpMessageNotReadableException("broken json",
                new MockHttpInputMessage(new byte[0]));

        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleUnreadableBody(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "INVALID_REQUEST_BODY");
        assertThat(body(response).getMessage()).isEqualTo("Request body is missing or invalid");
    }

    @Test
    @DisplayName("Should map bean validation errors to 400 with field details")
    void shouldMapValidationErrors() {
        // Given
        final BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "card");
        binding.addError(new FieldError("card", "name", null, false, null, null, "must not be null"));
        final MethodArgumentNotValidException ex = new MethodArgumentNotValidException(null, binding);

        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleValidationErrors(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        assertThat(body(response).getValidationErrors()).hasSize(1);
        assertThat(body(response).getValidationErrors().get(0).getField()).isEqualTo("name");
        assertThat(body(response).getValidationErrors().get(0).getMessage()).isEqualTo("must not be null");
    }

    @Test
    @DisplayName("Should map collection validation errors to INVALID_COLLECTION_DATA and no-store")
    void shouldMapCollectionValidationErrors() {
        final ResponseEntity<ErrorResponse> collection = this.handler.handleValidationErrors(validationException(),
                new MockHttpServletRequest("POST", "/collection"));
        assertError(collection, HttpStatus.BAD_REQUEST, "INVALID_COLLECTION_DATA");
        assertThat(collection.getHeaders().getCacheControl()).isEqualTo("no-store");

        final ResponseEntity<ErrorResponse> item = this.handler.handleValidationErrors(validationException(),
                new MockHttpServletRequest("PUT", "/collection/7"));
        assertError(item, HttpStatus.BAD_REQUEST, "INVALID_COLLECTION_DATA");
        assertThat(item.getHeaders().getCacheControl()).isEqualTo("no-store");

        final ResponseEntity<ErrorResponse> unknown = this.handler.handleValidationErrors(validationException(),
                request());
        assertError(unknown, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        assertThat(unknown.getHeaders().getCacheControl()).isNull();
    }

    @Test
    @DisplayName("Should tolerate a null URI while deciding refresh failures")
    void shouldTolerateNullUriOnRefreshFailure() {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/auth/refresh") {
            @Override
            public String getRequestURI() {
                return null;
            }
        };

        final ResponseEntity<ErrorResponse> response = this.handler
                .handleInvalidRefreshToken(new InvalidRefreshTokenException(), request);

        assertError(response, HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN");
        assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    @DisplayName("Should map constraint violations to 400 with field details")
    void shouldMapConstraintViolation() {
        // Given
        final Set<jakarta.validation.ConstraintViolation<Sample>> violations = VALIDATOR
                .validate(new Sample(null));
        final ConstraintViolationException ex = new ConstraintViolationException(violations);

        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleConstraintViolation(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "CONSTRAINT_VIOLATION");
        assertThat(body(response).getValidationErrors()).hasSize(1);
        assertThat(body(response).getValidationErrors().get(0).getField()).isEqualTo("name");
    }

    @ParameterizedTest(name = "{index}: {1}")
    @MethodSource("integrityMessages")
    @DisplayName("Should explain data integrity failures with a stable message")
    void shouldExplainDataIntegrityViolation(String cause, String expectedMessage) {
        final DataIntegrityViolationException exception = cause == null
                ? new DataIntegrityViolationException((String) null)
                : new DataIntegrityViolationException(cause);

        final ResponseEntity<ErrorResponse> response = this.handler.handleDataIntegrityViolation(exception, request());

        assertMapped(response, HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION");
        assertThat(body(response).getMessage()).isEqualTo(expectedMessage);
    }

    static Stream<Arguments> integrityMessages() {
        return Stream.of(
                Arguments.of("duplicate key value violates unique constraint",
                        "A record with this unique identifier already exists"),
                Arguments.of("violates foreign key constraint", "Referenced entity does not exist"),
                Arguments.of("something else", "Data integrity violation occurred"),
                Arguments.of(null, "Data integrity violation occurred"));
    }

    @ParameterizedTest(name = "{index}: expected type {1}")
    @MethodSource("typeMismatches")
    @DisplayName("Should name the parameter and its expected type on a mismatch")
    void shouldMapTypeMismatch(Class<?> expectedType, String expectedLabel) {
        final MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException("abc", expectedType,
                "id", null, new NumberFormatException("abc"));

        final ResponseEntity<ErrorResponse> response = this.handler.handleTypeMismatch(ex, request());

        assertMapped(response, HttpStatus.BAD_REQUEST, "INVALID_PARAMETER_TYPE");
        assertThat(body(response).getMessage())
                .isEqualTo("Invalid value for parameter 'id'. Expected type: " + expectedLabel);
    }

    static Stream<Arguments> typeMismatches() {
        return Stream.of(
                Arguments.of(Integer.class, "Integer"),
                Arguments.of((Class<?>) null, "unknown"));
    }

    @Test
    @DisplayName("Should hide unexpected exception details behind a 500")
    void shouldMapGenericException() {
        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleGenericException(
                new IllegalStateException("database exploded"), request());

        // Then
        assertMapped(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR");
        assertThat(body(response).getMessage()).doesNotContain("database exploded");
    }

    @Test
    @DisplayName("Should clear the cookie on a failed refresh but not on a failed login")
    void shouldClearCookieOnlyOnRefreshFailure() {
        final ResponseEntity<ErrorResponse> refresh = this.handler.handleInvalidRefreshToken(
                new InvalidRefreshTokenException(), new MockHttpServletRequest("POST", "/auth/refresh"));

        assertThat(refresh.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
                .contains("mtg_refresh_token=", "Max-Age=0", "HttpOnly");
        assertThat(refresh.getHeaders().getCacheControl()).isEqualTo("no-store");

        final ResponseEntity<ErrorResponse> login = this.handler.handleInvalidCredentials(
                new InvalidCredentialsException(), new MockHttpServletRequest("POST", "/auth/login"));
        assertThat(login.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    @DisplayName("Should map invalid account action token to a generic 400")
    void shouldMapInvalidAccountActionToken() {
        final ResponseEntity<ErrorResponse> response = this.handler.handleInvalidAccountActionToken(
                new InvalidAccountActionTokenException(), request());

        assertMapped(response, HttpStatus.BAD_REQUEST, "INVALID_ACTION_TOKEN");
        assertThat(body(response).getMessage()).doesNotContain("email", "password");
    }

    @Test
    @DisplayName("Should map throttling to 429 with Retry-After")
    void shouldMapRateLimitExceeded() {
        final ResponseEntity<ErrorResponse> response = this.handler.handleRateLimitExceeded(
                new RateLimitExceededException(37), request());

        assertMapped(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED");
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("37");
        assertThat(body(response).getMessage()).doesNotContain("username", "192.0.2.");

        final ResponseEntity<ErrorResponse> clamped = this.handler.handleRateLimitExceeded(
                new RateLimitExceededException(0), request());
        assertThat(clamped.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
    }

    @Test
    @DisplayName("Should fail closed with 503 when rate-limit storage is down")
    void shouldMapRateLimitStoreUnavailable() {
        final ResponseEntity<ErrorResponse> response = this.handler.handleRateLimitStoreUnavailable(
                new RateLimitStoreUnavailableException(), request());

        assertMapped(response, HttpStatus.SERVICE_UNAVAILABLE, "RATE_LIMIT_UNAVAILABLE");
        assertThat(body(response).getMessage()).doesNotContain("password", "token");
    }

    private static MethodArgumentNotValidException validationException() {
        final BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "collectionEntry");
        binding.addError(new FieldError("collectionEntry", "card_id", null, false, null, null, "must not be null"));
        return new MethodArgumentNotValidException(null, binding);
    }

    private record Sample(@NotNull String name) {
    }
}
