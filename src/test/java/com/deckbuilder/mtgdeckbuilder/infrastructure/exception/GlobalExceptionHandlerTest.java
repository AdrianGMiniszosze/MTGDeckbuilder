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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Set;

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

    @Test
    @DisplayName("Should map card not found to 404")
    void shouldMapCardNotFound() {
        assertMapped(handler.handleCardNotFound(new CardNotFoundException(7L), request()), HttpStatus.NOT_FOUND,
                "CARD_NOT_FOUND");
    }

    @Test
    @DisplayName("Should map deck not found to 404")
    void shouldMapDeckNotFound() {
        assertMapped(handler.handleDeckNotFound(new DeckNotFoundException(7L), request()), HttpStatus.NOT_FOUND,
                "DECK_NOT_FOUND");
    }

    @Test
    @DisplayName("Should map invalid user data to 400")
    void shouldMapInvalidUserData() {
        assertMapped(handler.handleInvalidUserData(new InvalidUserDataException("hashed_password is required"),
                request()), HttpStatus.BAD_REQUEST, "INVALID_USER_DATA");
    }

    @Test
    @DisplayName("Should map invalid current password to 400")
    void shouldMapInvalidCurrentPassword() {
        assertMapped(handler.handleInvalidCurrentPassword(new InvalidCurrentPasswordException(), request()),
                HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD");
    }

    @Test
    @DisplayName("Should map invalid deck composition to 400")
    void shouldMapInvalidDeckComposition() {
        assertMapped(handler.handleInvalidDeckComposition(new InvalidDeckCompositionException("bad section"), request()),
                HttpStatus.BAD_REQUEST, "INVALID_DECK_COMPOSITION");
    }

    @Test
    @DisplayName("Should map duplicate card to 400")
    void shouldMapDuplicateCard() {
        assertMapped(handler.handleDuplicateCard(new DuplicateCardException("Lightning Bolt", 5, 4), request()),
                HttpStatus.BAD_REQUEST, "DUPLICATE_CARD_LIMIT_EXCEEDED");
    }

    @Test
    @DisplayName("Should map format violation to 400")
    void shouldMapFormatViolation() {
        assertMapped(handler.handleFormatViolation(new FormatViolationException("Lightning Bolt", "Standard", "banned"),
                request()), HttpStatus.BAD_REQUEST, "FORMAT_VIOLATION");
    }

    @Test
    @DisplayName("Should map user not found to 404")
    void shouldMapUserNotFound() {
        assertMapped(handler.handleUserNotFound(new UserNotFoundException(7L), request()), HttpStatus.NOT_FOUND,
                "USER_NOT_FOUND");
    }

    @Test
    @DisplayName("Should map tag not found to 404")
    void shouldMapTagNotFound() {
        assertMapped(handler.handleTagNotFound(new TagNotFoundException(7L), request()), HttpStatus.NOT_FOUND,
                "TAG_NOT_FOUND");
    }

    @Test
    @DisplayName("Should map a missing card tag to 404")
    void shouldMapCardTagNotFound() {
        assertMapped(handler.handleCardTagNotFound(new CardTagNotFoundException(7L, 9L), request()),
                HttpStatus.NOT_FOUND, "CARD_TAG_NOT_FOUND");
    }

    @Test
    @DisplayName("Should map a duplicate card tag to 409")
    void shouldMapDuplicateCardTag() {
        assertMapped(handler.handleDuplicateCardTag(new DuplicateCardTagException(7L, 9L), request()),
                HttpStatus.CONFLICT, "CARD_TAG_EXISTS");
    }

    @Test
    @DisplayName("Should map an invalid card tag to 400")
    void shouldMapInvalidCardTag() {
        assertMapped(handler.handleInvalidCardTag(new InvalidCardTagException("confidence must be between 0 and 1"),
                request()), HttpStatus.BAD_REQUEST, "INVALID_CARD_TAG");
    }

    @Test
    @DisplayName("Should map set not found to 404")
    void shouldMapSetNotFound() {
        assertMapped(handler.handleSetNotFound(new SetNotFoundException(7L), request()), HttpStatus.NOT_FOUND,
                "SET_NOT_FOUND");
    }

    @Test
    @DisplayName("Should map format not found to 404")
    void shouldMapFormatNotFound() {
        assertMapped(handler.handleFormatNotFound(new FormatNotFoundException(7L), request()), HttpStatus.NOT_FOUND,
                "FORMAT_NOT_FOUND");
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
        final ResponseEntity<ErrorResponse> response = handler.handleDeckNotLegal(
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
        final ResponseEntity<ErrorResponse> response = handler.handleUnreadableBody(ex, request());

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
        final ResponseEntity<ErrorResponse> response = handler.handleValidationErrors(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        assertThat(body(response).getValidationErrors()).hasSize(1);
        assertThat(body(response).getValidationErrors().get(0).getField()).isEqualTo("name");
        assertThat(body(response).getValidationErrors().get(0).getMessage()).isEqualTo("must not be null");
    }

    @Test
    @DisplayName("Should map collection validation errors to INVALID_COLLECTION_DATA and no-store")
    void shouldMapCollectionValidationErrors() {
        final ResponseEntity<ErrorResponse> response = handler.handleValidationErrors(validationException(),
                new MockHttpServletRequest("POST", "/collection"));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_COLLECTION_DATA");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    @DisplayName("Should recognise a collection item URI as a collection request")
    void shouldRecogniseCollectionItemValidationErrors() {
        final ResponseEntity<ErrorResponse> response = handler.handleValidationErrors(validationException(),
                new MockHttpServletRequest("PUT", "/collection/7"));

        assertError(response, HttpStatus.BAD_REQUEST, "INVALID_COLLECTION_DATA");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    @DisplayName("Should fall back when the request URI is null")
    void shouldFallBackWhenRequestUriIsNull() {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/collection") {
            @Override
            public String getRequestURI() {
                return null;
            }
        };

        final ResponseEntity<ErrorResponse> response = handler.handleValidationErrors(validationException(),
                request);

        assertError(response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        assertThat(response.getHeaders().getCacheControl()).isNull();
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

        final ResponseEntity<ErrorResponse> response = handler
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
        final ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "CONSTRAINT_VIOLATION");
        assertThat(body(response).getValidationErrors()).hasSize(1);
        assertThat(body(response).getValidationErrors().get(0).getField()).isEqualTo("name");
    }

    @Test
    @DisplayName("Should describe duplicate keys as an existing record")
    void shouldExplainDuplicateKey() {
        // When
        final ResponseEntity<ErrorResponse> response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("duplicate key value violates unique constraint"), request());

        // Then
        assertMapped(response, HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION");
        assertThat(body(response).getMessage()).isEqualTo("A record with this unique identifier already exists");
    }

    @Test
    @DisplayName("Should describe foreign keys as a missing reference")
    void shouldExplainForeignKey() {
        // When
        final ResponseEntity<ErrorResponse> response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("violates foreign key constraint"), request());

        // Then
        assertThat(body(response).getMessage()).isEqualTo("Referenced entity does not exist");
    }

    @Test
    @DisplayName("Should fall back to a generic message when the cause is unknown")
    void shouldFallBackToGenericIntegrityMessage() {
        // When
        final ResponseEntity<ErrorResponse> response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("something else"), request());

        // Then
        assertThat(body(response).getMessage()).isEqualTo("Data integrity violation occurred");
    }

    @Test
    @DisplayName("Should keep the generic message when the exception has no message")
    void shouldHandleMissingIntegrityMessage() {
        // When
        final ResponseEntity<ErrorResponse> response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException((String) null), request());

        // Then
        assertMapped(response, HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION");
        assertThat(body(response).getMessage()).isEqualTo("Data integrity violation occurred");
    }

    @Test
    @DisplayName("Should name the parameter and its expected type on a mismatch")
    void shouldMapTypeMismatch() {
        // Given
        final MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException("abc", Integer.class,
                "id", null, new NumberFormatException("abc"));

        // When
        final ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "INVALID_PARAMETER_TYPE");
        assertThat(body(response).getMessage())
                .isEqualTo("Invalid value for parameter 'id'. Expected type: Integer");
    }

    @Test
    @DisplayName("Should say unknown when the expected type is not available")
    void shouldMapTypeMismatchWithoutType() {
        // Given
        final MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException("abc", null, "id", null,
                new NumberFormatException("abc"));

        // When
        final ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex, request());

        // Then
        assertThat(body(response).getMessage()).isEqualTo("Invalid value for parameter 'id'. Expected type: unknown");
    }

    @Test
    @DisplayName("Should hide unexpected exception details behind a 500")
    void shouldMapGenericException() {
        // When
        final ResponseEntity<ErrorResponse> response = handler.handleGenericException(
                new IllegalStateException("database exploded"), request());

        // Then
        assertMapped(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR");
        assertThat(body(response).getMessage()).doesNotContain("database exploded");
    }

    @Test
    @DisplayName("Should map invalid credentials to a generic 401")
    void shouldMapInvalidCredentials() {
        assertMapped(handler.handleInvalidCredentials(new InvalidCredentialsException(), request()),
                HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    }

    @Test
    @DisplayName("Should map an invalid refresh token to 401")
    void shouldMapInvalidRefreshToken() {
        assertMapped(handler.handleInvalidRefreshToken(new InvalidRefreshTokenException(), request()),
                HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN");
    }

    @Test
    @DisplayName("Should clear the cookie on a failed refresh but not on a failed login")
    void shouldClearCookieOnlyOnRefreshFailure() {
        final ResponseEntity<ErrorResponse> refresh = handler.handleInvalidRefreshToken(
                new InvalidRefreshTokenException(), new MockHttpServletRequest("POST", "/auth/refresh"));

        assertThat(refresh.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
                .contains("mtg_refresh_token=", "Max-Age=0", "HttpOnly");
        assertThat(refresh.getHeaders().getCacheControl()).isEqualTo("no-store");

        final ResponseEntity<ErrorResponse> login = handler.handleInvalidCredentials(
                new InvalidCredentialsException(), new MockHttpServletRequest("POST", "/auth/login"));
        assertThat(login.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    @DisplayName("Should map a disabled account to 403")
    void shouldMapAccountDisabled() {
        assertMapped(handler.handleAccountDisabled(new AccountDisabledException(), request()), HttpStatus.FORBIDDEN,
                "ACCOUNT_DISABLED");
    }

    @Test
    @DisplayName("Should map an unverified email to 403")
    void shouldMapEmailNotVerified() {
        assertMapped(handler.handleEmailNotVerified(new EmailNotVerifiedException(), request()),
                HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED");
    }

    @Test
    @DisplayName("Should map invalid account action token to a generic 400")
    void shouldMapInvalidAccountActionToken() {
        final ResponseEntity<ErrorResponse> response = handler.handleInvalidAccountActionToken(
                new InvalidAccountActionTokenException(), request());

        assertMapped(response, HttpStatus.BAD_REQUEST, "INVALID_ACTION_TOKEN");
        assertThat(body(response).getMessage()).doesNotContain("email", "password");
    }

    @Test
    @DisplayName("Should map a duplicate user to 409")
    void shouldMapDuplicateUser() {
        assertMapped(handler.handleDuplicateUser(new DuplicateUserException("username", "johndoe"), request()),
                HttpStatus.CONFLICT, "USER_ALREADY_EXISTS");
    }

    @Test
    @DisplayName("Should map missing authentication to 401")
    void shouldMapUnauthenticated() {
        assertMapped(handler.handleUnauthenticated(new UnauthenticatedException(), request()), HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED");
    }

    @Test
    @DisplayName("Should map ownership failures to 403")
    void shouldMapForbiddenOperation() {
        assertMapped(handler.handleForbidden(new ForbiddenOperationException("not yours"), request()),
                HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("Should map Spring security denials to 403")
    void shouldMapSpringAccessDenied() {
        assertMapped(handler.handleForbidden(new org.springframework.security.access.AccessDeniedException("nope"),
                request()), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("Should map throttling to 429 with Retry-After")
    void shouldMapRateLimitExceeded() {
        final ResponseEntity<ErrorResponse> response = handler.handleRateLimitExceeded(
                new RateLimitExceededException(37), request());

        assertMapped(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED");
        assertThat(response.getHeaders().getFirst(org.springframework.http.HttpHeaders.RETRY_AFTER)).isEqualTo("37");
        assertThat(body(response).getMessage()).doesNotContain("username", "192.0.2.");
    }

    @Test
    @DisplayName("Should keep Retry-After at least one second")
    void shouldClampRetryAfter() {
        final ResponseEntity<ErrorResponse> response = handler.handleRateLimitExceeded(
                new RateLimitExceededException(0), request());

        assertThat(response.getHeaders().getFirst(org.springframework.http.HttpHeaders.RETRY_AFTER)).isEqualTo("1");
    }

    @Test
    @DisplayName("Should fail closed with 503 when rate-limit storage is down")
    void shouldMapRateLimitStoreUnavailable() {
        final ResponseEntity<ErrorResponse> response = handler.handleRateLimitStoreUnavailable(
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
