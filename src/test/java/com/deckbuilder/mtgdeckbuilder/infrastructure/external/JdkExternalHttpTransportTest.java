package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlFetchFailedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlTooLargeException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("JDK External HTTP Transport Tests")
class JdkExternalHttpTransportTest {

	private HttpServer server;
	private URI baseUri;
	private ExternalImportProperties properties;
	private JdkExternalHttpTransport transport;

	@BeforeEach
	void setUp() throws Exception {
		this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		this.server.createContext("/ok", exchange -> {
			final byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream stream = exchange.getResponseBody()) {
				stream.write(body);
			}
		});
		this.server.createContext("/redirect", exchange -> {
			exchange.getResponseHeaders().add("Location", "/ok");
			exchange.sendResponseHeaders(302, -1);
			exchange.close();
		});
		this.server.createContext("/error", exchange -> {
			exchange.sendResponseHeaders(503, -1);
			exchange.close();
		});
		this.server.createContext("/large", exchange -> {
			final byte[] body = "x".repeat(2_000).getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, body.length);
			try (OutputStream stream = exchange.getResponseBody()) {
				stream.write(body);
			}
		});
		this.server.createContext("/stream", exchange -> {
			final byte[] body = "y".repeat(2_000).getBytes(StandardCharsets.UTF_8);
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream stream = exchange.getResponseBody()) {
				stream.write(body);
			}
		});
		this.server.createContext("/slow", exchange -> {
			try {
				Thread.sleep(300);
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
			}
			exchange.sendResponseHeaders(200, -1);
			exchange.close();
		});
		this.server.start();
		this.baseUri = URI.create("http://127.0.0.1:" + this.server.getAddress().getPort());
		this.properties = new ExternalImportProperties();
		this.properties.setConnectTimeout(Duration.ofSeconds(2));
		this.properties.setReadTimeout(Duration.ofSeconds(2));
		this.properties.setMaxResponseBytes(1_024);
		this.transport = new JdkExternalHttpTransport();
	}

	@AfterEach
	void tearDown() {
		if (this.server != null) {
			this.server.stop(0);
		}
	}

	@Test
	@DisplayName("Should read a successful body, return redirects one hop and map HTTP errors")
	void shouldHandleResponses() {
		final ExternalHttpResponse ok = this.transport.get(this.baseUri.resolve("/ok"), this.properties);
		assertThat(ok.statusCode()).isEqualTo(200);
		assertThat(new String(ok.body(), StandardCharsets.UTF_8)).isEqualTo("{\"ok\":true}");

		final ExternalHttpResponse redirect = this.transport.get(this.baseUri.resolve("/redirect"), this.properties);
		assertThat(redirect.statusCode()).isEqualTo(302);
		assertThat(redirect.location()).isEqualTo("/ok");
		assertThat(redirect.body()).isEmpty();

		final ExternalHttpResponse error = this.transport.get(this.baseUri.resolve("/error"), this.properties);
		assertThat(error.statusCode()).isEqualTo(503);
	}

	@Test
	@DisplayName("Should reject oversized known and streamed responses")
	void shouldRejectOversizedResponses() {
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/large"), this.properties))
			.isInstanceOf(ImportUrlTooLargeException.class);
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/stream"), this.properties))
			.isInstanceOf(ImportUrlTooLargeException.class);
	}

	@Test
	@DisplayName("Should translate timeouts, connection failures and interruptions")
	void shouldTranslateNetworkFailures() {
		this.properties.setReadTimeout(Duration.ofMillis(30));
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/slow"), this.properties))
			.isInstanceOf(ImportUrlFetchFailedException.class)
			.hasMessageContaining("timed out");

		this.server.stop(0);
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/ok"), this.properties))
			.isInstanceOf(ImportUrlFetchFailedException.class);
	}

	@Test
	@DisplayName("Should translate interruption and keep the interrupt flag")
	void shouldTranslateInterruption() {
		Thread.currentThread().interrupt();
		try {
			assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/ok"), this.properties))
				.isInstanceOf(ImportUrlFetchFailedException.class)
				.hasMessageContaining("interrupted");
			assertThat(Thread.currentThread().isInterrupted()).isTrue();
		} finally {
			Thread.interrupted();
		}
	}
}
