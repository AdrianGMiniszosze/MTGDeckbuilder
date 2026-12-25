package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlFetchFailedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlTooLargeException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidImportUrlException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("External Deck URL Fetcher Tests")
class ExternalDeckUrlFetcherTest {

	private static final URI API_URI = URI.create("https://archidekt.com/api/decks/123/");

	@Mock
	private ExternalHttpTransport transport;

	@Mock
	private HostAddressResolver resolver;

	private ExternalImportProperties properties;
	private ExternalDeckUrlFetcher fetcher;

	@BeforeEach
	void setUp() {
		this.properties = new ExternalImportProperties();
		this.fetcher = new ExternalDeckUrlFetcher(this.transport, this.resolver, this.properties);
	}

	@Test
	@DisplayName("Should parse only HTTPS URLs without credentials or odd ports")
	void shouldParseUrls() {
		assertThat(this.fetcher.parseUrl("https://archidekt.com/decks/1/#section"))
			.isEqualTo(URI.create("https://archidekt.com/decks/1/"));
		assertThat(this.fetcher.parseUrl("https://archidekt.com:443/decks/1"))
			.isEqualTo(URI.create("https://archidekt.com:443/decks/1"));
		assertThatThrownBy(() -> this.fetcher.fetch(URI.create("/relative")))
			.isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl(null)).isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl(" ")).isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl("https://archidekt.com/" + "a".repeat(2_100)))
			.isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl("not a url")).isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl("http://archidekt.com/decks/1"))
			.isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl("https://user:pass@archidekt.com/decks/1"))
			.isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl("https://archidekt.com:8443/decks/1"))
			.isInstanceOf(InvalidImportUrlException.class);
		assertThatThrownBy(() -> this.fetcher.parseUrl("https:///missing-host"))
			.isInstanceOf(InvalidImportUrlException.class);
		assertThat(ExternalDeckUrlFetcher.isKnownUnsupportedHost("Moxfield.com")).isTrue();
		assertThat(ExternalDeckUrlFetcher.isKnownUnsupportedHost("archidekt.com")).isFalse();
		assertThat(ExternalDeckUrlFetcher.isKnownUnsupportedHost(null)).isFalse();
	}

	@Test
	@DisplayName("Should fetch a successful allowed response after public DNS validation")
	void shouldFetchSuccessfully() throws Exception {
		when(this.resolver.resolve("archidekt.com")).thenReturn(List.of(publicAddress()));
		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, "{\"cards\":[]}".getBytes(StandardCharsets.UTF_8)));

		final ExternalDeckUrlFetcher.FetchedExternalResource result = this.fetcher.fetch(API_URI);

		assertThat(result.finalUri()).isEqualTo(API_URI);
		assertThat(result.body()).isEqualTo("{\"cards\":[]}");
		verify(this.transport).get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class));
	}

	@Test
	@DisplayName("Should keep the www allowlist host through URL validation and transport")
	void shouldFetchWwwWhenOnlyWwwIsAllowed() throws Exception {
		final URI wwwUri = URI.create("https://www.archidekt.com/api/decks/123/");
		final InetAddress address = publicAddress();
		this.properties.setAllowedHosts(List.of("www.archidekt.com"));
		when(this.resolver.resolve("www.archidekt.com")).thenReturn(List.of(address));
		when(this.transport.get(eq(wwwUri), eq(List.of(address)), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, "ok".getBytes(StandardCharsets.UTF_8)));

		assertThat(this.fetcher.fetch(wwwUri).finalUri()).isEqualTo(wwwUri);
		verify(this.transport).get(eq(wwwUri), eq(List.of(address)), any(ExternalImportProperties.class));
	}

	@Test
	@DisplayName("Should revalidate every allowed redirect and reject unsafe redirect targets")
	void shouldFollowOnlySafeRedirects() throws Exception {
		final URI redirected = URI.create("https://archidekt.com/api/decks/456/");
		when(this.resolver.resolve("archidekt.com")).thenReturn(List.of(publicAddress()));
		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, redirected.toString(), new byte[0]));
		when(this.transport.get(eq(redirected), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, "ok".getBytes(StandardCharsets.UTF_8)));

		assertThat(this.fetcher.fetch(API_URI).finalUri()).isEqualTo(redirected);
		verify(this.resolver, times(2)).resolve("archidekt.com");

		when(this.transport.get(eq(redirected), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, "https://evil.example/deck", new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(redirected)).isInstanceOf(InvalidImportUrlException.class);
		verify(this.transport, never()).get(eq(URI.create("https://evil.example/deck")), any(), any());

		when(this.transport.get(eq(redirected), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, "//evil.example/deck", new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(redirected)).isInstanceOf(InvalidImportUrlException.class);

		when(this.transport.get(eq(redirected), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, "https://archidekt.com:8443/deck", new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(redirected)).isInstanceOf(InvalidImportUrlException.class);
	}

	@Test
	@DisplayName("Should bound redirects and reject missing, malformed and non-success responses")
	void shouldRejectBadResponses() throws Exception {
		when(this.resolver.resolve("archidekt.com")).thenReturn(List.of(publicAddress()));
		this.properties.setMaxRedirects(0);
		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, API_URI.toString(), new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		this.properties.setMaxRedirects(3);
		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, null, new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, " ", new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(302, "http://[", new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(500, null, new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(199, null, new byte[0]));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		this.properties.setMaxResponseBytes(4);
		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, "12345".getBytes(StandardCharsets.UTF_8)));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlTooLargeException.class);

		when(this.transport.get(eq(API_URI), eq(List.of(publicAddress())), any(ExternalImportProperties.class)))
			.thenReturn(new ExternalHttpResponse(200, null, null));
		assertThat(this.fetcher.fetch(API_URI).body()).isEmpty();
	}

	@Test
	@DisplayName("Should reject disallowed hosts and private, loopback, metadata and local IP addresses")
	void shouldBlockSsrfTargets() throws Exception {
		assertThatThrownBy(() -> this.fetcher.fetch(URI.create("https://evil.example/deck")))
			.isInstanceOf(InvalidImportUrlException.class);
		verify(this.resolver, never()).resolve(any());

		final String[] blocked = {"127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254",
				"100.64.0.1", "0.0.0.0", "192.0.2.1", "198.51.100.1", "203.0.113.1", "224.0.0.1",
				"::1", "fc00::1", "fec0::1", "fe80::1", "::ffff:127.0.0.1",
				"2002:7f00:1::", "2001:0:4136:e378:8000:63bf:3fff:fdd2"};
		for (final String address : blocked) {
			when(this.resolver.resolve("archidekt.com")).thenReturn(List.of(InetAddress.getByName(address)));
			assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).as(address)
				.isInstanceOf(InvalidImportUrlException.class);
		}
		when(this.resolver.resolve("archidekt.com"))
			.thenReturn(List.of(publicAddress(), InetAddress.getByName("10.0.0.1")));
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(InvalidImportUrlException.class);
		verify(this.transport, never()).get(any(), any(), any());
	}

	@Test
	@DisplayName("Should distinguish DNS failures and cover public address classification")
	void shouldClassifyAddressesAndDnsFailures() throws Exception {
		doThrow(new UnknownHostException("missing")).when(this.resolver).resolve("archidekt.com");
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		doReturn(List.of()).when(this.resolver).resolve("archidekt.com");
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		doReturn(null).when(this.resolver).resolve("archidekt.com");
		assertThatThrownBy(() -> this.fetcher.fetch(API_URI)).isInstanceOf(ImportUrlFetchFailedException.class);

		assertThat(ExternalDeckUrlFetcher.isPublicAddress(null)).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("93.184.216.34"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("8.8.8.8"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2606:4700:4700::1111"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2001:4860:4860::8888"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2000::1"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2001:1::1"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2001:db8::1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2001:db9::1"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("198.18.0.1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("198.19.0.1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("192.0.2.1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("192.0.0.1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("64:ff9b::a00:1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("64:ff9b:1::a00:1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("64:ff9b:1234::1"))).isTrue();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("2002:7f00:1::"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(
				InetAddress.getByName("2001:0:4136:e378:8000:63bf:3fff:fdd2"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("224.0.0.1"))).isFalse();
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(InetAddress.getByName("240.0.0.1"))).isFalse();
		final byte[] mapped = new byte[16];
		mapped[10] = (byte) 0xff;
		mapped[11] = (byte) 0xff;
		mapped[12] = 127;
		mapped[15] = 1;
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(Inet6Address.getByAddress(null, mapped, -1))).isFalse();
		final byte[] ipv4Compatible = new byte[16];
		ipv4Compatible[12] = 8;
		ipv4Compatible[13] = 8;
		ipv4Compatible[14] = 8;
		ipv4Compatible[15] = 8;
		assertThat(ExternalDeckUrlFetcher.isPublicAddress(
				Inet6Address.getByAddress(null, ipv4Compatible, -1))).isFalse();
	}

	private static InetAddress publicAddress() throws Exception {
		return InetAddress.getByName("93.184.216.34");
	}
}
