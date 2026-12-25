package com.deckbuilder.mtgdeckbuilder.contract;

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
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.RefreshCookieService;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.AuthSession;
import com.deckbuilder.mtgdeckbuilder.model.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Auth Controller Tests")
class AuthControllerTest {

	@Mock
	private AuthService authService;

	@Mock
	private UserService userService;

	@Mock
	private AccountLifecycleService accountLifecycleService;

	@Mock
	private AccountSecurityService accountSecurityService;

	@Mock
	private UserMapper userMapper;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@Mock
	private RefreshCookieService refreshCookieService;

	@Mock
	private AuthIdentityRateLimiter identityRateLimiter;

	@InjectMocks
	private AuthController authController;

	private static final Actor ACTOR = new Actor(3L, "johndoe", false);

	@Test
	@DisplayName("Should fail when the authenticated user no longer exists")
	void shouldFailWhenCurrentUserIsGone() {
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.userService.findById(3L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> this.authController.getCurrentUser()).isInstanceOf(UserNotFoundException.class);
	}

	private static ResponseCookie cookie(String value) {
		return ResponseCookie.from("mtg_refresh_token", value).httpOnly(true).secure(false).path("/auth")
				.maxAge(Duration.ofDays(7)).sameSite("Strict").build();
	}

	private static ResponseCookie expiredCookie() {
		return ResponseCookie.from("mtg_refresh_token", "").httpOnly(true).secure(false).path("/auth")
				.maxAge(Duration.ZERO).sameSite("Strict").build();
	}
}
