package com.deckbuilder.mtgdeckbuilder.infrastructure.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Private Link Configuration Properties Tests")
class PrivateLinkPropertiesTest {

	@Test
	@DisplayName("Should validate share-link TTL defaults and bounds")
	void shouldValidateShareLinkProperties() {
		final ShareLinkProperties properties = new ShareLinkProperties();
		properties.validate();
		assertThat(properties.getDefaultTtlDays()).isEqualTo(30);
		assertThat(properties.getMaxTtlDays()).isEqualTo(365);
		assertThat(properties.getShareBaseUrl()).isNull();

		properties.setDefaultTtlDays(0);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setDefaultTtlDays(30);
		properties.setMaxTtlDays(29);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setMaxTtlDays(3651);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setMaxTtlDays(365);
		properties.setShareBaseUrl("x".repeat(501));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setShareBaseUrl("https://share.example");
		properties.validate();
	}

	@Test
	@DisplayName("Should validate external import allowlist, redirects, timeouts and size")
	void shouldValidateExternalImportProperties() {
		final ExternalImportProperties properties = new ExternalImportProperties();
		properties.validate();
		assertThat(properties.isAllowedHost("ARCHIDEKT.COM")).isTrue();
		assertThat(properties.isAllowedHost("evil.example")).isFalse();
		assertThat(properties.isAllowedHost(null)).isFalse();

		properties.setAllowedHosts(null);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setAllowedHosts(List.of());
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setAllowedHosts(List.of(" "));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setAllowedHosts(java.util.Arrays.asList((String) null));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setAllowedHosts(List.of("host/path"));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setAllowedHosts(List.of("host:443"));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setAllowedHosts(List.of(" Archidekt.COM "));
		properties.validate();
		assertThat(properties.getAllowedHosts()).containsExactly("archidekt.com");

		properties.setMaxRedirects(-1);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setMaxRedirects(11);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setMaxRedirects(3);
		properties.setConnectTimeout(null);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setConnectTimeout(Duration.ofSeconds(-1));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setConnectTimeout(Duration.ZERO);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setConnectTimeout(Duration.ofSeconds(1));
		properties.setReadTimeout(null);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setReadTimeout(Duration.ofSeconds(-1));
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setReadTimeout(Duration.ZERO);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setReadTimeout(Duration.ofSeconds(1));
		properties.setMaxResponseBytes(1_023);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setMaxResponseBytes(10_000_001);
		assertThatThrownBy(properties::validate).isInstanceOf(IllegalArgumentException.class);
		properties.setMaxResponseBytes(1_024);
		properties.validate();
	}
}
