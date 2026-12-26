package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.web.cors.CorsConfiguration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DisplayName("Security Config Tests")
class SecurityConfigTest {

	@Test
	@DisplayName("Should map the role claim to a Spring authority")
	void shouldConvertRoleClaim() {
		final SecurityConfig config = config();
		final Jwt token = Jwt.withTokenValue("token").header("alg", "HS256").subject("admin")
				.claim("role", "ADMIN").build();

		assertThat(config.jwtAuthenticationConverter().convert(token).getAuthorities())
				.contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
	}

	@Test
	@DisplayName("Should return no authorities when role claim is absent")
	void shouldHandleMissingRoleClaim() {
		final JwtAuthenticationConverter converter = config().jwtAuthenticationConverter();
		final Jwt token = Jwt.withTokenValue("token").header("alg", "HS256").subject("johndoe").build();

		assertThat(converter.convert(token).getAuthorities())
				.noneMatch(authority -> authority.getAuthority().startsWith("ROLE_"));
	}

	@Test
	@DisplayName("Should allow credentials only for the explicit origin allowlist")
	void shouldEnableCredentialedCors() {
		final CorsProperties properties = new CorsProperties();
		properties.setAllowedOrigins(List.of("http://localhost:3000"));

		final CorsConfiguration configuration = config().corsConfigurationSource(properties)
			.getCorsConfiguration(new MockHttpServletRequest());

		assertThat(configuration).isNotNull();
		assertThat(configuration.getAllowCredentials()).isTrue();
		assertThat(configuration.getAllowedOrigins()).containsExactly("http://localhost:3000");
		assertThat(configuration.getAllowedHeaders()).containsExactly("Authorization", "Content-Type", "If-Match");
		assertThat(configuration.getExposedHeaders()).containsExactly("Retry-After");
	}

	private static SecurityConfig config() {
		return new SecurityConfig(mock(JwtService.class),
				new RestAuthenticationEntryPoint(new ObjectMapper()),
				new RestAccessDeniedHandler(new ObjectMapper()));
	}
}
