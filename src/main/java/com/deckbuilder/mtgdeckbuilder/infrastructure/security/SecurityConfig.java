package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Set;

/**
 * Stateless JWT security. Public reads stay anonymous; every write and every
 * personal resource needs a bearer token. Ownership rules that depend on the
 * loaded row live in {@code DeckAccessPolicy}.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class SecurityConfig {

	private static final Set<String> PUBLIC_AUTH_POST_PATHS = Set.of("/auth/register", "/auth/login",
			"/auth/refresh", "/auth/logout", "/auth/verify-email", "/auth/verify-email/resend",
			"/auth/password-reset/request", "/auth/password-reset", "/auth/email/confirm");

	private final JwtService jwtService;
	private final RestAuthenticationEntryPoint authenticationEntryPoint;
	private final RestAccessDeniedHandler accessDeniedHandler;

	@Bean
	public JwtDecoder jwtDecoder() {
		// Fail fast at startup when the web profile has no usable secret.
		return this.jwtService.decoder();
	}

	/**
	 * Public auth endpoints are cookie/token-payload driven. An expired or malformed
	 * bearer left over from a dead session must not block logout or refresh, so
	 * those routes ignore the Authorization header entirely.
	 */
	@Bean
	public BearerTokenResolver bearerTokenResolver() {
		final DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
		return request -> PUBLIC_AUTH_POST_PATHS.contains(request.getRequestURI())
				&& "POST".equalsIgnoreCase(request.getMethod()) ? null : delegate.resolve(request);
	}

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, CorsProperties corsProperties) throws Exception {
		// CSRF is disabled intentionally: authenticated calls use bearer JWTs, and the
		// only cookie (refresh token) is HttpOnly, SameSite=Strict and scoped to /auth.
		http.csrf(AbstractHttpConfigurer::disable)
				.cors(cors -> cors.configurationSource(corsConfigurationSource(corsProperties)))
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.httpBasic(AbstractHttpConfigurer::disable).formLogin(AbstractHttpConfigurer::disable)
				.logout(AbstractHttpConfigurer::disable)
				.authorizeHttpRequests(auth -> auth.requestMatchers("/error").permitAll()
						.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
						.requestMatchers(HttpMethod.POST, "/auth/register", "/auth/login", "/auth/refresh",
								"/auth/logout", "/auth/verify-email", "/auth/verify-email/resend",
								"/auth/password-reset/request", "/auth/password-reset", "/auth/email/confirm")
						.permitAll()
						.requestMatchers(HttpMethod.GET, "/cards/**", "/sets/**", "/formats/**", "/tags/**")
						.permitAll().requestMatchers(HttpMethod.GET, "/decks", "/decks/*", "/decks/*/validation",
								"/shared/decks/*")
						.permitAll()
						.requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
						.requestMatchers("/actuator/**").hasRole("ADMIN")
						.anyRequest().authenticated())
				.oauth2ResourceServer(oauth2 -> oauth2
						.bearerTokenResolver(bearerTokenResolver())
						.authenticationEntryPoint(this.authenticationEntryPoint)
						.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
				.exceptionHandling(exceptions -> exceptions
						.authenticationEntryPoint(this.authenticationEntryPoint)
						.accessDeniedHandler(this.accessDeniedHandler));

		return http.build();
	}

	@Bean
	public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
		final CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(properties.getAllowedOrigins());
		configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
		configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "If-Match"));
		configuration.setExposedHeaders(List.of("Retry-After"));
		// Credentialed CORS is required so the browser sends and stores the
		// HttpOnly refresh cookie; origins remain an explicit allowlist.
		configuration.setAllowCredentials(true);
		configuration.setMaxAge(3600L);

		final UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", configuration);
		return source;
	}

	/**
	 * Maps the {@code role} claim to a Spring Security authority so
	 * {@code hasRole('ADMIN')} works for real access tokens. The default
	 * converter only reads the OAuth2 {@code scope}/{@code scp} claims.
	 */
	@Bean
	public JwtAuthenticationConverter jwtAuthenticationConverter() {
		final JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(jwt -> {
			final String role = jwt.getClaimAsString("role");
			return role == null ? List.of() : List.of(new SimpleGrantedAuthority("ROLE_" + role));
		});
		return converter;
	}
}
