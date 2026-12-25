package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.AuthApi;
import com.deckbuilder.apigenerator.openapi.api.model.LoginRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.EmailChangeConfirmRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.EmailChangeRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.EmailRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PasswordChangeRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PasswordResetConfirmRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.RegisterRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.TokenResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.UserDTO;
import com.deckbuilder.apigenerator.openapi.api.model.VerifyEmailRequestDTO;
import com.deckbuilder.mtgdeckbuilder.application.AuthService;
import com.deckbuilder.mtgdeckbuilder.application.UserService;
import com.deckbuilder.mtgdeckbuilder.application.implement.AccountLifecycleService;
import com.deckbuilder.mtgdeckbuilder.application.implement.AccountSecurityService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.UserMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidRefreshTokenException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.UserNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthIdentityRateLimiter;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthRateLimitEndpoint;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieService;
import com.deckbuilder.mtgdeckbuilder.model.AuthSession;
import com.deckbuilder.mtgdeckbuilder.model.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class AuthController implements AuthApi {
	private final AuthService authService;
	private final UserService userService;
	private final AccountLifecycleService accountLifecycleService;
	private final AccountSecurityService accountSecurityService;
	private final UserMapper userMapper;
	private final CurrentActorProvider currentActorProvider;
	private final RefreshCookieService refreshCookieService;
	private final AuthIdentityRateLimiter identityRateLimiter;

	@Override
	public ResponseEntity<UserDTO> registerUser(@Valid RegisterRequestDTO registerRequestDTO) {
		final User user = User.builder().name(registerRequestDTO.getName())
				.username(registerRequestDTO.getUsername()).email(registerRequestDTO.getEmail())
				.country(registerRequestDTO.getCountry()).hashedPassword(registerRequestDTO.getPassword()).build();
		final User created = this.accountLifecycleService.register(user);
		return ResponseEntity.status(HttpStatus.CREATED).body(this.userMapper.toUserDTO(created));
	}

	@Override
	public ResponseEntity<TokenResponseDTO> loginUser(@Valid LoginRequestDTO loginRequestDTO) {
		this.identityRateLimiter.checkLogin(loginRequestDTO.getUsername());
		final AuthSession session = this.authService.login(loginRequestDTO.getUsername(),
				loginRequestDTO.getPassword());
		return ResponseEntity.ok()
			.headers(cookieHeaders(this.refreshCookieService.create(session.refreshToken())))
			.body(toResponse(session));
	}

	@Override
	public ResponseEntity<TokenResponseDTO> refreshTokens() {
		final String refreshToken = this.refreshCookieService.read()
			.orElseThrow(InvalidRefreshTokenException::new);
		final AuthSession session = this.authService.refresh(refreshToken);
		return ResponseEntity.ok()
			.headers(cookieHeaders(this.refreshCookieService.create(session.refreshToken())))
			.body(toResponse(session));
	}

	@Override
	public ResponseEntity<Void> logoutUser() {
		this.refreshCookieService.read().ifPresent(this.authService::logout);
		return ResponseEntity.noContent()
			.headers(cookieHeaders(this.refreshCookieService.clear()))
			.build();
	}

	@Override
	public ResponseEntity<Void> verifyEmail(@Valid VerifyEmailRequestDTO verifyEmailRequestDTO) {
		this.accountLifecycleService.verifyEmail(verifyEmailRequestDTO.getVerification_token());
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<Void> resendVerificationEmail(@Valid EmailRequestDTO emailRequestDTO) {
		if (this.identityRateLimiter.allowEmailAction(AuthRateLimitEndpoint.EMAIL_RESEND,
				emailRequestDTO.getEmail())) {
			this.accountLifecycleService.resendVerification(emailRequestDTO.getEmail());
		}
		return ResponseEntity.accepted().build();
	}

	@Override
	public ResponseEntity<Void> requestPasswordReset(@Valid EmailRequestDTO emailRequestDTO) {
		if (this.identityRateLimiter.allowEmailAction(AuthRateLimitEndpoint.PASSWORD_RESET_REQUEST,
				emailRequestDTO.getEmail())) {
			this.accountLifecycleService.requestPasswordReset(emailRequestDTO.getEmail());
		}
		return ResponseEntity.accepted().build();
	}

	@Override
	public ResponseEntity<Void> resetPassword(@Valid PasswordResetConfirmRequestDTO passwordResetConfirmRequestDTO) {
		this.accountLifecycleService.resetPassword(passwordResetConfirmRequestDTO.getReset_token(),
				passwordResetConfirmRequestDTO.getNew_password());
		return ResponseEntity.noContent()
			.headers(cookieHeaders(this.refreshCookieService.clear()))
			.build();
	}

	@Override
	public ResponseEntity<Void> changePassword(@Valid PasswordChangeRequestDTO passwordChangeRequestDTO) {
		final var actor = this.currentActorProvider.requireActor();
		this.accountSecurityService.changePassword(actor, passwordChangeRequestDTO.getCurrent_password(),
				passwordChangeRequestDTO.getNew_password());
		return ResponseEntity.noContent()
			.headers(cookieHeaders(this.refreshCookieService.clear()))
			.build();
	}

	@Override
	public ResponseEntity<Void> requestEmailChange(@Valid EmailChangeRequestDTO emailChangeRequestDTO) {
		final var actor = this.currentActorProvider.requireActor();
		this.accountSecurityService.requestEmailChange(actor, emailChangeRequestDTO.getCurrent_password(),
				emailChangeRequestDTO.getNew_email());
		return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).build();
	}

	@Override
	public ResponseEntity<Void> confirmEmailChange(@Valid EmailChangeConfirmRequestDTO emailChangeConfirmRequestDTO) {
		this.accountSecurityService.confirmEmailChange(emailChangeConfirmRequestDTO.getChange_token());
		return ResponseEntity.noContent()
			.headers(cookieHeaders(this.refreshCookieService.clear()))
			.build();
	}

	@Override
	public ResponseEntity<UserDTO> getCurrentUser() {
		final var actor = this.currentActorProvider.requireActor();
		final User user = this.userService.findById(actor.userId())
				.orElseThrow(() -> new UserNotFoundException(actor.userId()));
		return ResponseEntity.ok(this.userMapper.toUserDTO(user));
	}

	private static TokenResponseDTO toResponse(AuthSession session) {
		return TokenResponseDTO.builder().access_token(session.accessToken())
				.token_type("Bearer").expires_in((int) session.expiresIn()).build();
	}

	private static HttpHeaders cookieHeaders(ResponseCookie cookie) {
		final HttpHeaders headers = new HttpHeaders();
		headers.add(HttpHeaders.SET_COOKIE, cookie.toString());
		headers.setCacheControl(CacheControl.noStore());
		return headers;
	}
}
