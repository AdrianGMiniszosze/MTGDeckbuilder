package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import jakarta.servlet.http.Cookie;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.Optional;

/**
 * Builds, reads and clears the HttpOnly refresh-token cookie. The raw token is
 * never exposed outside this service or the auth controller response.
 */
@Component
@RequiredArgsConstructor
public class RefreshCookieService {

	public static final String COOKIE_NAME = "mtg_refresh_token";

	private final RefreshCookieProperties properties;
	private final JwtProperties jwtProperties;

	/**
	 * Reads the refresh token from the current request, if present.
	 */
	public Optional<String> read() {
		final RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
		if (!(attributes instanceof ServletRequestAttributes servletRequestAttributes)) {
			return Optional.empty();
		}
		final Cookie[] cookies = servletRequestAttributes.getRequest().getCookies();
		if (cookies == null) {
			return Optional.empty();
		}
		for (Cookie cookie : cookies) {
			if (COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
				return Optional.of(cookie.getValue());
			}
		}
		return Optional.empty();
	}

	/**
	 * Builds the cookie for a freshly issued refresh token.
	 */
	public ResponseCookie create(String token) {
		return base(token).maxAge(this.jwtProperties.getRefreshTokenTtl()).build();
	}

	/**
	 * Builds an expired cookie that removes the browser value.
	 */
	public ResponseCookie clear() {
		return base("").maxAge(Duration.ZERO).build();
	}

	private ResponseCookie.ResponseCookieBuilder base(String value) {
		return ResponseCookie.from(COOKIE_NAME, value).httpOnly(true).secure(this.properties.isSecure())
				.path(this.properties.getPath()).sameSite(this.properties.getSameSite());
	}
}
