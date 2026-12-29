package com.deckbuilder.mtgdeckbuilder.infrastructure.exception;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieService;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotNull;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.beans.TypeMismatchException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import com.deckbuilder.mtgdeckbuilder.infrastructure.observability.RequestIdFilter;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("Global Exception Handler Tests")
class GlobalExceptionHandlerTest {

    private static final String PATH = "/api/test";

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    private final TestGlobalExceptionHandler handler = new TestGlobalExceptionHandler(
            new RefreshCookieService(new RefreshCookieProperties(), new JwtProperties()));
    private final ObjectMapper objectMapper = new ObjectMapper();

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

    @ParameterizedTest(name = "{index}: {0} -> {2}")
    @MethodSource("mvcErrors")
    @DisplayName("Should map Spring MVC exceptions to the standard error envelope")
    void shouldMapMvcExceptions(Exception exception, HttpStatusCode status, String error) {
        final ResponseEntity<Object> response = this.handler.mapMvc(exception, status,
                new ServletWebRequest(request()));

        assertThat(response.getStatusCode()).isEqualTo(status);
        assertThat(response.getBody()).isInstanceOf(ErrorResponse.class);
        final ErrorResponse body = (ErrorResponse) response.getBody();
        assertThat(body.isSuccess()).isFalse();
        assertThat(body.getError()).isEqualTo(error);
        assertThat(body.getStatus()).isEqualTo(status.value());
        assertThat(body.getPath()).isEqualTo(PATH);
        assertThat(body.getTimestamp()).isNotNull();
        assertThat(body.getMessage()).isNotBlank();
    }

    private static Stream<Arguments> mvcErrors() {
        return Stream.of(
                Arguments.of(mock(HttpRequestMethodNotSupportedException.class), HttpStatus.METHOD_NOT_ALLOWED,
                        "METHOD_NOT_ALLOWED"),
                Arguments.of(mock(HttpMediaTypeNotSupportedException.class), HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "UNSUPPORTED_MEDIA_TYPE"),
                Arguments.of(mock(HttpMediaTypeNotAcceptableException.class), HttpStatus.NOT_ACCEPTABLE,
                        "NOT_ACCEPTABLE"),
                Arguments.of(mock(MissingServletRequestParameterException.class), HttpStatus.BAD_REQUEST,
                        "MISSING_REQUEST_PARAMETER"),
                Arguments.of(mock(MissingServletRequestPartException.class), HttpStatus.BAD_REQUEST,
                        "MISSING_REQUEST_PART"),
                Arguments.of(mock(HttpMessageNotReadableException.class), HttpStatus.BAD_REQUEST,
                        "INVALID_REQUEST_BODY"),
                Arguments.of(mock(MethodArgumentNotValidException.class), HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR"),
                Arguments.of(mock(HandlerMethodValidationException.class), HttpStatus.BAD_REQUEST,
                        "VALIDATION_ERROR"),
                Arguments.of(mock(HandlerMethodValidationException.class), HttpStatus.INTERNAL_SERVER_ERROR,
                        "INTERNAL_SERVER_ERROR"),
                Arguments.of(mock(MethodArgumentTypeMismatchException.class), HttpStatus.BAD_REQUEST,
                        "INVALID_PARAMETER_TYPE"),
                Arguments.of(mock(TypeMismatchException.class), HttpStatus.BAD_REQUEST, "INVALID_PARAMETER_TYPE"),
                Arguments.of(mock(NoHandlerFoundException.class), HttpStatus.NOT_FOUND, "NOT_FOUND"),
                Arguments.of(mock(NoResourceFoundException.class), HttpStatus.NOT_FOUND, "NOT_FOUND"),
                Arguments.of(new Exception(), HttpStatus.BAD_REQUEST, "BAD_REQUEST"),
                Arguments.of(new Exception(), HttpStatus.NOT_FOUND, "NOT_FOUND"),
                Arguments.of(new Exception(), HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED"),
                Arguments.of(new Exception(), HttpStatus.NOT_ACCEPTABLE, "NOT_ACCEPTABLE"),
                Arguments.of(new Exception(), HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE"),
                Arguments.of(new Exception(), HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR"),
                Arguments.of(new Exception(), HttpStatus.UNPROCESSABLE_ENTITY, "HTTP_ERROR"));
    }

    @Test
    @DisplayName("Should handle servlet and non-servlet requests when mapping MVC exceptions")
    void shouldHandleNonServletRequestInMvcMapping() {
        final ResponseEntity<Object> response = this.handler.mapMvc(new Exception(),
                HttpStatus.BAD_REQUEST, mock(WebRequest.class));

        assertThat(response.getBody()).isInstanceOf(ErrorResponse.class);
        assertThat(((ErrorResponse) response.getBody()).getPath()).isNull();
    }

    @Test
    @DisplayName("Should map oversized request bodies to 413 with the standard error envelope")
    void shouldMapOversizedRequestBody() {
        final ResponseEntity<ErrorResponse> response = this.handler.handleRequestBodyTooLarge(
                new RequestBodyTooLargeException(32), request());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().isSuccess()).isFalse();
        assertThat(response.getBody().getError()).isEqualTo("REQUEST_BODY_TOO_LARGE");
        assertThat(response.getBody().getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE.value());
        assertThat(response.getBody().getPath()).isEqualTo(PATH);
        assertThat(response.getBody().getTimestamp()).isNotNull();
    }

    @Test
    @DisplayName("Should adapt specialized and generic type mismatch exceptions")
    void shouldMapTypeMismatchHook() {
        final WebRequest request = new ServletWebRequest(request());
        final ResponseEntity<Object> specific = this.handler.mapTypeMismatch(
                mock(MethodArgumentTypeMismatchException.class), HttpHeaders.EMPTY,
                HttpStatus.BAD_REQUEST, request);
        final ResponseEntity<Object> generic = this.handler.mapTypeMismatch(
                new TypeMismatchException("bad", Integer.class), HttpHeaders.EMPTY,
                HttpStatus.BAD_REQUEST, request);

        assertThat(((ErrorResponse) specific.getBody()).getError()).isEqualTo("INVALID_PARAMETER_TYPE");
        assertThat(((ErrorResponse) generic.getBody()).getError()).isEqualTo("INVALID_PARAMETER_TYPE");
    }

    private static final class TestGlobalExceptionHandler extends GlobalExceptionHandler {
        private TestGlobalExceptionHandler(RefreshCookieService refreshCookieService) {
            super(refreshCookieService);
        }

        private ResponseEntity<Object> mapMvc(Exception exception, HttpStatusCode status, WebRequest request) {
            return this.handleExceptionInternal(exception, null, HttpHeaders.EMPTY, status, request);
        }

        private ResponseEntity<Object> mapTypeMismatch(TypeMismatchException exception, HttpHeaders headers,
                HttpStatusCode status, WebRequest request) {
            return this.handleTypeMismatch(exception, headers, status, request);
        }
    }

    @ParameterizedTest(name = "{index}: {1} -> {2}")
    @MethodSource("domainErrors")
    @DisplayName("Should map each domain exception to its HTTP status and error code")
    void shouldMapDomainExceptions(DomainException ex, HttpStatus status, String error) {
        assertMapped(this.handler.handleDomainException(ex, request()), status, error);
    }

    @Test
    @DisplayName("Should not expose user-provided values in domain error responses")
    void shouldHideUserProvidedValuesFromDomainErrorResponse() {
        final String sentinel = "sensitive-user@example.test";
        final ResponseEntity<ErrorResponse> response = this.handler.handleDomainException(
                new DuplicateUserException("email", sentinel), request());
        final ResponseEntity<ErrorResponse> cardTagResponse = this.handler.handleDomainException(
                new InvalidCardTagException(sentinel), request());

        assertMapped(response, HttpStatus.CONFLICT, "USER_ALREADY_EXISTS");
        assertThat(body(response).getMessage()).doesNotContain(sentinel);
        assertMapped(cardTagResponse, HttpStatus.BAD_REQUEST, "INVALID_CARD_TAG");
        assertThat(body(cardTagResponse).getMessage())
                .isEqualTo("Card tag data is invalid; check tag_id, weight or confidence")
                .doesNotContain(sentinel);
    }

    @Test
    @DisplayName("Should not expose dynamic identifiers or values in domain error responses")
    void shouldHideDynamicValuesFromDomainErrorResponses() {
        final UUID uuid = UUID.fromString("98765432-1234-5678-9876-123456789012");
        final long numericSentinel = 987654321L;
        final String tagSentinel = "private-tag-value";
        final List<DomainException> exceptions = List.of(
                new TaggingRunNotFoundException(uuid),
                new TaggingRecommendationNotFoundException(uuid),
                new TaggerTagNotFoundException(uuid),
                new StaleDeckVersionException(numericSentinel, numericSentinel + 1, numericSentinel + 2),
                new DeckImportHasUnresolvedException((int) numericSentinel),
                new DuplicateCardTagException(numericSentinel, numericSentinel + 1),
                new CanonicalCardTagProposalNotFoundException(uuid),
                new CanonicalCardTagNotFoundException(uuid),
                new CollectionEntryNotFoundException(numericSentinel),
                new FolderNotFoundException(numericSentinel),
                new FolderNotEmptyException(numericSentinel),
                new CanonicalCardTagAssignmentNotFoundException(numericSentinel, tagSentinel),
                new CardTagNotFoundException(numericSentinel, numericSentinel + 1),
                new CollectionQuantityLimitException((int) numericSentinel));

        for (final DomainException exception : exceptions) {
            final ResponseEntity<ErrorResponse> response = this.handler.handleDomainException(exception, request());
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getMessage()).doesNotContain(uuid.toString(),
                    tagSentinel, Long.toString(numericSentinel), Long.toString(numericSentinel + 1),
                    Long.toString(numericSentinel + 2));
        }
    }

    @Test
    @DisplayName("Should redact shared-deck tokens in error paths")
    void shouldRedactSharedDeckTokenInErrorPath() {
        final String token = "share-token-sentinel";
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/shared/decks/" + token);

        final ResponseEntity<ErrorResponse> response = this.handler.handleDomainException(
                new ShareLinkNotFoundException(), request);

        assertError(response, HttpStatus.NOT_FOUND, "SHARE_LINK_NOT_FOUND");
        assertThat(body(response).getPath()).isEqualTo("/shared/decks/{token}");
        assertThat(body(response).getPath()).doesNotContain(token);
    }

    static Stream<Arguments> domainErrors() {
        return Stream.of(
                Arguments.of(new AccountDisabledException(), HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED"),
                Arguments.of(new CardNotFoundException(7L), HttpStatus.NOT_FOUND, "CARD_NOT_FOUND"),
                Arguments.of(new CardTagNotFoundException(7L, 9L), HttpStatus.NOT_FOUND, "CARD_TAG_NOT_FOUND"),
                Arguments.of(new CollectionEntryNotFoundException(7L), HttpStatus.NOT_FOUND,
                        "COLLECTION_ENTRY_NOT_FOUND"),
                Arguments.of(new CollectionQuantityLimitException(9999), HttpStatus.BAD_REQUEST,
                        "COLLECTION_QUANTITY_LIMIT"),
                Arguments.of(new DeckNotFoundException(7L), HttpStatus.NOT_FOUND, "DECK_NOT_FOUND"),
                Arguments.of(new DuplicateCardException("Lightning Bolt", 5, 4), HttpStatus.BAD_REQUEST,
                        "DUPLICATE_CARD_LIMIT_EXCEEDED"),
                Arguments.of(new DuplicateCardTagException(7L, 9L), HttpStatus.CONFLICT, "CARD_TAG_EXISTS"),
                Arguments.of(new DuplicateUserException("username", "johndoe"), HttpStatus.CONFLICT,
                        "USER_ALREADY_EXISTS"),
                Arguments.of(new EmailNotVerifiedException(), HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED"),
                Arguments.of(new FolderNameConflictException("Commander"), HttpStatus.CONFLICT,
                        "FOLDER_NAME_CONFLICT"),
                Arguments.of(new FolderNotEmptyException(7L), HttpStatus.CONFLICT, "FOLDER_NOT_EMPTY"),
                Arguments.of(new FolderNotFoundException(7L), HttpStatus.NOT_FOUND, "FOLDER_NOT_FOUND"),
                Arguments.of(new FormatNotFoundException(7L), HttpStatus.NOT_FOUND, "FORMAT_NOT_FOUND"),
                Arguments.of(new ImportUrlFetchFailedException("fetch failed"), HttpStatus.BAD_REQUEST,
                        "IMPORT_URL_FETCH_FAILED"),
                Arguments.of(new ImportUrlInvalidContentException("bad content"), HttpStatus.BAD_REQUEST,
                        "IMPORT_URL_INVALID_CONTENT"),
                Arguments.of(new ImportUrlTooLargeException("too large"), HttpStatus.BAD_REQUEST,
                        "IMPORT_URL_TOO_LARGE"),
                Arguments.of(new ImportUrlUnsupportedException("unsupported"), HttpStatus.BAD_REQUEST,
                        "IMPORT_URL_UNSUPPORTED"),
                Arguments.of(new InvalidImportUrlException("bad url"), HttpStatus.BAD_REQUEST, "INVALID_IMPORT_URL"),
                Arguments.of(new InvalidShareLinkDataException("bad ttl"), HttpStatus.BAD_REQUEST,
                        "INVALID_SHARE_LINK_DATA"),
                Arguments.of(new ShareLinkNotFoundException(), HttpStatus.NOT_FOUND,
                        "SHARE_LINK_NOT_FOUND"),
                Arguments.of(new FormatViolationException("Lightning Bolt", "Standard", "banned"),
                        HttpStatus.BAD_REQUEST, "FORMAT_VIOLATION"),
                Arguments.of(new InvalidAccountActionTokenException(), HttpStatus.BAD_REQUEST,
                        "INVALID_ACTION_TOKEN"),
                Arguments.of(new InvalidCardTagException("confidence must be between 0 and 1"),
                        HttpStatus.BAD_REQUEST, "INVALID_CARD_TAG"),
                Arguments.of(new InvalidCollectionDataException("bad filter"), HttpStatus.BAD_REQUEST,
                        "INVALID_COLLECTION_DATA"),
                Arguments.of(new InvalidCredentialsException(), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS"),
                Arguments.of(new InvalidCurrentPasswordException(), HttpStatus.BAD_REQUEST,
                        "INVALID_CURRENT_PASSWORD"),
                Arguments.of(new InvalidDeckCompositionException("bad section"), HttpStatus.BAD_REQUEST,
                        "INVALID_DECK_COMPOSITION"),
                Arguments.of(new InvalidFolderDataException("bad folder"), HttpStatus.BAD_REQUEST,
                        "INVALID_FOLDER_DATA"),
                Arguments.of(new InvalidQueryParameterException("count must be between 1 and 50"),
                        HttpStatus.BAD_REQUEST, "INVALID_PARAMETER"),
                Arguments.of(new InvalidRefreshTokenException(), HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN"),
                Arguments.of(new InvalidUserDataException("hashed_password is required"), HttpStatus.BAD_REQUEST,
                        "INVALID_USER_DATA"),
                Arguments.of(new SetNotFoundException(7L), HttpStatus.NOT_FOUND, "SET_NOT_FOUND"),
                Arguments.of(new TaggerTagNotFoundException(UUID.randomUUID()), HttpStatus.NOT_FOUND,
                        "TAGGER_TAG_NOT_FOUND"),
                Arguments.of(new TaggerVersionNotFoundException(), HttpStatus.NOT_FOUND,
                        "TAGGER_VERSION_NOT_FOUND"),
                Arguments.of(new TaggerMappingNotFoundException(), HttpStatus.NOT_FOUND,
                        "TAGGER_MAPPING_NOT_FOUND"),
                Arguments.of(new TaggerMappingConflictException(), HttpStatus.CONFLICT,
                        "TAGGER_MAPPING_CONFLICT"),
                Arguments.of(new StaleDeckVersionException(7L, 2L, 3L), HttpStatus.CONFLICT,
                        "STALE_DECK_VERSION"),
                Arguments.of(new TagNotFoundException(7L), HttpStatus.NOT_FOUND, "TAG_NOT_FOUND"),
                Arguments.of(new UnauthenticatedException(), HttpStatus.UNAUTHORIZED, "UNAUTHORIZED"),
                Arguments.of(new UserNotFoundException(7L), HttpStatus.NOT_FOUND, "USER_NOT_FOUND"));
    }

    @Test
    @DisplayName("Should keep collection errors non-cacheable")
    void shouldKeepCollectionErrorsNonCacheable() {
        final ResponseEntity<ErrorResponse> response = this.handler.handleDomainException(
                new InvalidCollectionDataException("bad filter"),
                new MockHttpServletRequest("GET", "/collection"));

        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    @DisplayName("Should map an illegal deck to 409 and expose its issues")
    void shouldMapDeckNotLegal() {
        // Given
        final DeckIssue issue = DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.DECK_TOO_SMALL)
                .message("Deck has 4 cards, minimum is 60").build();
        final long deckIdSentinel = 987654321L;
        final DeckValidationResult validation = DeckValidationResult.builder().deckId(deckIdSentinel).issues(List.of(issue))
                .validationStatus(ValidationStatus.ILLEGAL).build();

        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleDeckNotLegal(
                new DeckNotLegalException(deckIdSentinel, validation), request());

        // Then
        assertMapped(response, HttpStatus.CONFLICT, "DECK_NOT_LEGAL");
        assertThat(body(response).getMessage()).doesNotContain(Long.toString(deckIdSentinel));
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
        binding.addError(new FieldError("card", "name", "credential-sentinel", false, null, null,
                "must not be null"));
        final MethodArgumentNotValidException ex = new MethodArgumentNotValidException(null, binding);

        // When
        final ResponseEntity<ErrorResponse> response = this.handler.handleValidationErrors(ex, request());

        // Then
        assertMapped(response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
        assertThat(body(response).getValidationErrors()).hasSize(1);
        assertThat(body(response).getValidationErrors().get(0).getField()).isEqualTo("name");
        assertThat(body(response).getValidationErrors().get(0).getMessage()).isEqualTo("must not be null");
        final String json = this.objectMapper.writeValueAsString(body(response));
        assertThat(json).doesNotContain("rejectedValue", "credential-sentinel");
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
    @DisplayName("Should map deck import validation errors to INVALID_IMPORT_TEXT")
    void shouldMapDeckImportValidationErrors() {
        final ResponseEntity<ErrorResponse> importText = this.handler.handleValidationErrors(validationException(),
                new MockHttpServletRequest("POST", "/decks/7/import"));
        assertError(importText, HttpStatus.BAD_REQUEST, "INVALID_IMPORT_TEXT");

        final ResponseEntity<ErrorResponse> importUrl = this.handler.handleValidationErrors(validationException(),
                new MockHttpServletRequest("POST", "/decks/7/import-url"));
        assertError(importUrl, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");

        final MockHttpServletRequest nullUri = new MockHttpServletRequest("POST", "/decks/7/import") {
            @Override
            public String getRequestURI() {
                return null;
            }
        };
        final ResponseEntity<ErrorResponse> unknown = this.handler.handleValidationErrors(validationException(),
                nullUri);
        assertError(unknown, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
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
                .handleDomainException(new InvalidRefreshTokenException(), request);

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
    @DisplayName("Should not log domain values or exception details")
    void shouldNotLogSensitiveFailureDetails() {
        final String sentinel = "postgres-password-sentinel";
        final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        logger.addAppender(appender);
        MDC.put(RequestIdFilter.MDC_KEY, "req-unit-123");

        try {
            this.handler.handleDomainException(new DuplicateUserException("email", sentinel), request());
            this.handler.handleDataIntegrityViolation(
                    new DataIntegrityViolationException("duplicate key; detail: " + sentinel), request());
            this.handler.handleGenericException(new IllegalStateException(sentinel), request());
            this.handler.handleUnreadableBody(new HttpMessageNotReadableException(sentinel,
                    new MockHttpInputMessage(new byte[0])), request());
            this.handler.handleConstraintViolation(new ConstraintViolationException(sentinel, Set.of()), request());

            assertThat(appender.list).isNotEmpty();
            assertThat(appender.list).allSatisfy(event -> {
                assertThat(event.getFormattedMessage()).doesNotContain(sentinel, "duplicate key");
                assertThat(event.getThrowableProxy()).isNull();
            });
            assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage)
                    .anySatisfy(message -> assertThat(message).contains(
                            "Data integrity violation; requestId=req-unit-123",
                            "DataIntegrityViolationException"))
                    .anySatisfy(message -> assertThat(message).contains(
                            "Unexpected error occurred; requestId=req-unit-123", "IllegalStateException"));
        } finally {
            MDC.remove(RequestIdFilter.MDC_KEY);
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    @DisplayName("Should log a sanitized nested cause and stack trace for unexpected 500 errors")
    void shouldLogSanitizedCauseTraceForGenericFailure() {
        final String rootDetail = "internal-db-detail-107";
        final String nestedDetail = "nested-cause-detail-107";
        final IllegalStateException exception = new IllegalStateException(rootDetail,
                new IllegalArgumentException(nestedDetail));
        final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        logger.addAppender(appender);
        MDC.put(RequestIdFilter.MDC_KEY, "req-generic-107");
        try {
            final ResponseEntity<ErrorResponse> response = this.handler.handleGenericException(exception, request());

            assertMapped(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR");
            assertThat(body(response).getMessage()).isEqualTo("An unexpected error occurred. Please try again later.");
            final String json = this.objectMapper.writeValueAsString(response.getBody());
            assertThat(json).doesNotContain(rootDetail, nestedDetail, "IllegalStateException",
                    "IllegalArgumentException", "Internal Server Error", "at com.deckbuilder");
            assertThat(appender.list).hasSize(1);
            final ILoggingEvent event = appender.list.getFirst();
            assertThat(event.getFormattedMessage())
                    .contains("Unexpected error occurred; requestId=req-generic-107", "IllegalStateException",
                            "trace=", "Caused by: java.lang.IllegalArgumentException", "GlobalExceptionHandlerTest")
                    .doesNotContain(rootDetail, nestedDetail);
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            MDC.remove(RequestIdFilter.MDC_KEY);
        }
    }

    @Test
    @DisplayName("Should log sanitized integrity failure cause without leaking SQL values to the response")
    void shouldLogSanitizedIntegrityCauseWithoutLeakingData() {
        final String sql = "insert into users (email) values ('leak@example.test')";
        final String nestedDetail = "Bearer integrity-token-sentinel";
        final DataIntegrityViolationException exception = new DataIntegrityViolationException(
                "duplicate key value violates unique constraint users_email_key; SQL [" + sql
                        + "]; detail Key (email)=(leak@example.test)",
                new IllegalStateException(nestedDetail));
        final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        logger.addAppender(appender);
        MDC.put(RequestIdFilter.MDC_KEY, "req-integrity-107");
        try {
            final ResponseEntity<ErrorResponse> response = this.handler.handleDataIntegrityViolation(exception, request());

            assertMapped(response, HttpStatus.CONFLICT, "DATA_INTEGRITY_VIOLATION");
            assertThat(body(response).getMessage()).isEqualTo("A record with this unique identifier already exists");
            final String json = this.objectMapper.writeValueAsString(response.getBody());
            assertThat(json).doesNotContain("users_email_key", "insert into", "leak@example.test", "email",
                    nestedDetail, "IllegalStateException", "at com.deckbuilder");
            assertThat(appender.list).hasSize(1);
            final ILoggingEvent event = appender.list.getFirst();
            assertThat(event.getFormattedMessage())
                    .contains("Data integrity violation; requestId=req-integrity-107", "DataIntegrityViolationException",
                            "trace=", "Caused by: java.lang.IllegalStateException", "GlobalExceptionHandlerTest")
                    .doesNotContain(sql, "users_email_key", "leak@example.test", nestedDetail, "duplicate key");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            MDC.remove(RequestIdFilter.MDC_KEY);
        }
    }

    @Test
    @DisplayName("Should correlate the logged requestId with the X-Request-ID response header through RequestIdFilter")
    void shouldCorrelateLoggedRequestIdWithFilterResponseHeader() throws Exception {
        final MockHttpServletRequest request = request();
        request.addHeader(RequestIdFilter.HEADER, "client-filter-107");
        final MockHttpServletResponse response = new MockHttpServletResponse();
        final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        logger.addAppender(appender);
        try {
            new RequestIdFilter().doFilter(request, response, (req, res) -> {
                final ResponseEntity<ErrorResponse> handled = this.handler.handleGenericException(
                        new IllegalStateException("filter-detail-107"), (HttpServletRequest) req);
                assertMapped(handled, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR");
            });

            assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo("client-filter-107");
            assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
            assertThat(appender.list).hasSize(1);
            final ILoggingEvent event = appender.list.getFirst();
            assertThat(event.getFormattedMessage()).contains("requestId=client-filter-107", "trace=");
            assertThat(event.getMDCPropertyMap().get(RequestIdFilter.MDC_KEY)).isEqualTo("client-filter-107");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
            MDC.remove(RequestIdFilter.MDC_KEY);
        }
    }

    @Test
    @DisplayName("Should never expose request body, bearer, cookie, email or token in logs or responses")
    void shouldNeverLogSensitiveRequestOrExceptionDetails() {
        final List<String> sentinels = List.of(
                "Bearer bearer-sentinel-107",
                "mtg_refresh_token=cookie-sentinel-107",
                "user@example.test",
                "token-sentinel-107",
                "{\"password\":\"body-sentinel-107\"}",
                "sql-detail-107");
        final MockHttpServletRequest request = request();
        request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer bearer-sentinel-107");
        request.addHeader(HttpHeaders.COOKIE, "mtg_refresh_token=cookie-sentinel-107");
        request.setContent("{\"email\":\"user@example.test\",\"password\":\"body-sentinel-107\"}".getBytes());
        final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.setContext((LoggerContext) LoggerFactory.getILoggerFactory());
        appender.start();
        logger.addAppender(appender);
        try {
            final ResponseEntity<ErrorResponse> generic = this.handler.handleGenericException(
                    new IllegalStateException(String.join("; ", sentinels)), request);
            final ResponseEntity<ErrorResponse> integrity = this.handler.handleDataIntegrityViolation(
                    new DataIntegrityViolationException(String.join("; ", sentinels)), request);
            final String combinedResponses = this.objectMapper.writeValueAsString(generic.getBody())
                    + this.objectMapper.writeValueAsString(integrity.getBody());

            final String[] forbidden = sentinels.toArray(String[]::new);
            assertThat(appender.list).hasSize(2);
            assertThat(appender.list).allSatisfy(event -> {
                assertThat(event.getFormattedMessage()).doesNotContain(forbidden);
                if (event.getThrowableProxy() != null) {
                    assertThat(event.getThrowableProxy().getMessage()).doesNotContain(forbidden);
                }
            });
            assertThat(combinedResponses).doesNotContain(forbidden);
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    @DisplayName("Should fail closed when a domain exception has no mapping")
    void shouldFailClosedForUnmappedDomainException() {
        final ResponseEntity<ErrorResponse> response = this.handler.handleDomainException(
                new UnmappedDomainException(), request());

        assertMapped(response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR");
    }

    @Test
    @DisplayName("Should map forbidden operations with a generic message")
    void shouldMapForbidden() {
        assertMapped(this.handler.handleForbidden(new ForbiddenOperationException("not yours"), request()),
                HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertMapped(this.handler.handleForbidden(new AccessDeniedException("nope"), request()),
                HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("Should clear the cookie on a failed refresh but not on a failed login")
    void shouldClearCookieOnlyOnRefreshFailure() {
        final ResponseEntity<ErrorResponse> refresh = this.handler.handleDomainException(
                new InvalidRefreshTokenException(), new MockHttpServletRequest("POST", "/auth/refresh"));

        assertThat(refresh.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
                .contains("mtg_refresh_token=", "Max-Age=0", "HttpOnly");
        assertThat(refresh.getHeaders().getCacheControl()).isEqualTo("no-store");

        final ResponseEntity<ErrorResponse> login = this.handler.handleDomainException(
                new InvalidCredentialsException(), new MockHttpServletRequest("POST", "/auth/login"));
        assertThat(login.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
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

    private static final class UnmappedDomainException extends DomainException {
        private UnmappedDomainException() {
            super("unmapped domain error");
        }
    }
}
