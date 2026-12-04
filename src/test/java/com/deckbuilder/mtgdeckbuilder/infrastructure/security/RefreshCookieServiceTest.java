package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("Refresh Cookie Service Tests")
class RefreshCookieServiceTest {

	@AfterEach
	void resetRequest() {
		RequestContextHolder.resetRequestAttributes();
	}

	@Test
	@DisplayName("Should build a hardened cookie with the refresh TTL")
	void shouldBuildCookie() {
		final RefreshCookieService service = service(true, "Strict");
		final ResponseCookie cookie = service.create("opaque-token");

		assertThat(cookie.getName()).isEqualTo(RefreshCookieService.COOKIE_NAME);
		assertThat(cookie.getValue()).isEqualTo("opaque-token");
		assertThat(cookie.isHttpOnly()).isTrue();
		assertThat(cookie.isSecure()).isTrue();
		assertThat(cookie.getPath()).isEqualTo("/auth");
		assertThat(cookie.getSameSite()).isEqualTo("Strict");
		assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(7));
		assertThat(cookie.toString()).contains("Max-Age=604800", "HttpOnly", "Secure", "SameSite=Strict");
	}

	@Test
	@DisplayName("Should omit Secure when the profile runs over plain HTTP")
	void shouldBuildInsecureCookieForDev() {
		final ResponseCookie cookie = service(false, "Strict").create("opaque-token");

		assertThat(cookie.isSecure()).isFalse();
		assertThat(cookie.toString()).doesNotContain("Secure");
	}

	@Test
	@DisplayName("Should clear the cookie with Max-Age=0 and the same attributes")
	void shouldClearCookie() {
		final ResponseCookie cookie = service(true, "Strict").clear();

		assertThat(cookie.getName()).isEqualTo(RefreshCookieService.COOKIE_NAME);
		assertThat(cookie.getValue()).isEmpty();
		assertThat(cookie.getMaxAge()).isZero();
		assertThat(cookie.isHttpOnly()).isTrue();
		assertThat(cookie.getPath()).isEqualTo("/auth");
		assertThat(cookie.toString()).contains("Max-Age=0", "HttpOnly", "Secure", "SameSite=Strict");
	}

	@Test
	@DisplayName("Should read the refresh cookie from the current request")
	void shouldReadCookie() {
		final MockHttpServletRequest request = new MockHttpServletRequest();
		request.setCookies(new Cookie("other", "ignored"), new Cookie(RefreshCookieService.COOKIE_NAME, "value"));
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

		assertThat(service(true, "Strict").read()).contains("value");
	}

	@Test
	@DisplayName("Should ignore absent, blank and unrelated cookies")
	void shouldIgnoreMissingCookies() {
		final RefreshCookieService service = service(true, "Strict");

		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
		assertThat(service.read()).isEmpty();

		final MockHttpServletRequest blank = new MockHttpServletRequest();
		blank.setCookies(new Cookie(RefreshCookieService.COOKIE_NAME, " "));
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(blank));
		assertThat(service.read()).isEmpty();

		final MockHttpServletRequest unrelated = new MockHttpServletRequest();
		unrelated.setCookies(new Cookie("other", "value"));
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(unrelated));
		assertThat(service.read()).isEmpty();
	}

	@Test
	@DisplayName("Should return empty outside a servlet request")
	void shouldIgnoreNonServletRequest() {
		RequestContextHolder.setRequestAttributes(mock(RequestAttributes.class));

		assertThat(service(true, "Strict").read()).isEmpty();
	}

	private static RefreshCookieService service(boolean secure, String sameSite) {
		final RefreshCookieProperties properties = new RefreshCookieProperties();
		properties.setPath("/auth");
		properties.setSameSite(sameSite);
		properties.setSecure(secure);

		final JwtProperties jwtProperties = new JwtProperties();
		jwtProperties.setRefreshTokenTtl(Duration.ofDays(7));
		return new RefreshCookieService(properties, jwtProperties);
	}
}
