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
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("External HTTP Transport Tests")
class JdkExternalHttpTransportTest {

	private HttpServer server;
	private URI baseUri;
	private ExternalImportProperties properties;
	private JdkExternalHttpTransport transport;
	private final AtomicReference<String> receivedHost = new AtomicReference<>();

	@BeforeEach
	void setUp() throws Exception {
		this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		this.server.createContext("/ok", exchange -> {
			this.receivedHost.set(exchange.getRequestHeaders().getFirst("Host"));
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
		this.server.createContext("/empty", exchange -> {
			exchange.sendResponseHeaders(204, -1);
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
		this.server.createContext("/trickle", exchange -> {
			exchange.sendResponseHeaders(200, 0);
			try (OutputStream stream = exchange.getResponseBody()) {
				for (int index = 0; index < 5; index++) {
					stream.write('x');
					stream.flush();
					Thread.sleep(100);
				}
			} catch (IOException ignored) {
				exchange.close();
			} catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				exchange.close();
			}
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
	void tearDown() throws IOException {
		if (this.server != null) {
			this.server.stop(0);
		}
		if (this.transport != null) {
			this.transport.close();
		}
	}

	@Test
	@DisplayName("Should read a successful body, return redirects one hop and map HTTP errors")
	void shouldHandleResponses() {
		final ExternalHttpResponse ok = this.transport.get(this.baseUri.resolve("/ok"), loopback(), this.properties);
		assertThat(ok.statusCode()).isEqualTo(200);
		assertThat(new String(ok.body(), StandardCharsets.UTF_8)).isEqualTo("{\"ok\":true}");

		final ExternalHttpResponse redirect = this.transport.get(this.baseUri.resolve("/redirect"), loopback(), this.properties);
		assertThat(redirect.statusCode()).isEqualTo(302);
		assertThat(redirect.location()).isEqualTo("/ok");
		assertThat(redirect.body()).isEmpty();

		final ExternalHttpResponse error = this.transport.get(this.baseUri.resolve("/error"), loopback(), this.properties);
		assertThat(error.statusCode()).isEqualTo(503);

		final ExternalHttpResponse empty = this.transport.get(this.baseUri.resolve("/empty"), loopback(), this.properties);
		assertThat(empty.statusCode()).isEqualTo(204);
		assertThat(empty.body()).isEmpty();
	}

	@Test
	@DisplayName("Should reject oversized known and streamed responses")
	void shouldRejectOversizedResponses() {
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/large"), loopback(), this.properties))
			.isInstanceOf(ImportUrlTooLargeException.class);
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/stream"), loopback(), this.properties))
			.isInstanceOf(ImportUrlTooLargeException.class);
	}

	@Test
	@DisplayName("Should translate timeouts, connection failures and interruptions")
	void shouldTranslateNetworkFailures() {
		this.properties.setReadTimeout(Duration.ofMillis(30));
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/slow"), loopback(), this.properties))
			.isInstanceOf(ImportUrlFetchFailedException.class)
			.hasMessageContaining("timed out");

		this.server.stop(0);
		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/ok"), loopback(), this.properties))
			.isInstanceOf(ImportUrlFetchFailedException.class);
	}

	@Test
	@DisplayName("Should enforce one total deadline across a slowly streamed response body")
	void shouldApplyDeadlineToWholeResponseBody() {
		this.properties.setConnectTimeout(Duration.ofMillis(100));
		this.properties.setReadTimeout(Duration.ofMillis(250));

		assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/trickle"), loopback(), this.properties))
			.isInstanceOf(ImportUrlFetchFailedException.class)
			.hasMessageContaining("timed out");
	}

	@Test
	@DisplayName("Should pin DNS resolution to validated addresses only")
	void shouldResolveOnlyPinnedAddresses() throws Exception {
		final JdkExternalHttpTransport.PinnedDnsResolver resolver =
				new JdkExternalHttpTransport.PinnedDnsResolver();
		assertThatThrownBy(() -> resolver.resolve("validated.example"))
			.isInstanceOf(UnknownHostException.class);

		resolver.pin("validated.example", loopback());
		assertThat(resolver.resolve("validated.example")).containsExactly(loopback().get(0));
		assertThat(resolver.resolveCanonicalHostname("validated.example")).isEqualTo("validated.example");
		assertThatThrownBy(() -> resolver.resolve("other.example"))
			.isInstanceOf(UnknownHostException.class);
		resolver.clear();
		assertThatThrownBy(() -> resolver.resolve("validated.example"))
			.isInstanceOf(UnknownHostException.class);
	}

	@Test
	@DisplayName("Should saturate oversized configured timeouts without overflowing")
	void shouldHandleVeryLargeTimeouts() {
		this.properties.setConnectTimeout(Duration.ofSeconds(Long.MAX_VALUE));
		this.properties.setReadTimeout(Duration.ofMillis(Long.MAX_VALUE));

		assertThat(this.transport.get(this.baseUri.resolve("/ok"), loopback(), this.properties).statusCode())
			.isEqualTo(200);
	}

	@Test
	@DisplayName("Should translate interruption and keep the interrupt flag")
	void shouldTranslateInterruption() {
		Thread.currentThread().interrupt();
		try {
			assertThatThrownBy(() -> this.transport.get(this.baseUri.resolve("/ok"), loopback(), this.properties))
				.isInstanceOf(ImportUrlFetchFailedException.class)
				.hasMessageContaining("interrupted");
			assertThat(Thread.currentThread().isInterrupted()).isTrue();
		} finally {
			Thread.interrupted();
		}
	}

	@Test
	@DisplayName("Should connect to validated IP while preserving original Host")
	void shouldPinValidatedAddressAndPreserveHost() throws Exception {
		final URI uri = URI.create("http://validated.example:" + this.server.getAddress().getPort() + "/ok");

		final ExternalHttpResponse response = this.transport.get(uri, loopback(), this.properties);

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(this.receivedHost.get()).isEqualTo("validated.example:" + this.server.getAddress().getPort());
	}

	private static List<InetAddress> loopback() {
		try {
			return List.of(InetAddress.getByName("127.0.0.1"));
		} catch (Exception ex) {
			throw new AssertionError(ex);
		}
	}
}
