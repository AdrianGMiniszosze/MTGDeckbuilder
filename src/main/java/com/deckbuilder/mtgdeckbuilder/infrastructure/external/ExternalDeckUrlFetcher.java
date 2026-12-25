package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlFetchFailedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlTooLargeException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidImportUrlException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Parses, allowlists and fetches external deck URLs. Every hop (initial and
 * redirect) is revalidated; DNS answers must be public addresses to stop SSRF
 * against loopback, private ranges, link-local metadata and IPv6 local ranges.
 */
@Component
@RequiredArgsConstructor
public class ExternalDeckUrlFetcher {

	private static final Set<String> UNSUPPORTED_HOSTS = Set.of("moxfield.com", "www.moxfield.com",
			"manabox.app", "www.manabox.app");
	private static final byte[] IPV4_MAPPED_PREFIX = new byte[12];
	private static final List<Cidr> BLOCKED_IPV4 = List.of(
		Cidr.v4(0, 0, 0, 0, 8),
		Cidr.v4(10, 0, 0, 0, 8),
		Cidr.v4(100, 64, 0, 0, 10),
		Cidr.v4(127, 0, 0, 0, 8),
		Cidr.v4(169, 254, 0, 0, 16),
		Cidr.v4(172, 16, 0, 0, 12),
		Cidr.v4(192, 0, 0, 0, 24),
		Cidr.v4(192, 0, 2, 0, 24),
		Cidr.v4(192, 168, 0, 0, 16),
		Cidr.v4(198, 18, 0, 0, 15),
		Cidr.v4(198, 51, 100, 0, 24),
		Cidr.v4(203, 0, 113, 0, 24),
		Cidr.v4(224, 0, 0, 0, 4),
		Cidr.v4(240, 0, 0, 0, 4));
	private static final List<Cidr> BLOCKED_IPV6_PREFIX = List.of(
		new Cidr(0x2002L, 0xffffL),
		new Cidr(0xfc00L, 0xfe00L),
		new Cidr(0xfec0L, 0xffc0L));

	static {
		IPV4_MAPPED_PREFIX[10] = (byte) 0xff;
		IPV4_MAPPED_PREFIX[11] = (byte) 0xff;
	}

	private final ExternalHttpTransport transport;
	private final HostAddressResolver addressResolver;
	private final ExternalImportProperties properties;

	public static boolean isKnownUnsupportedHost(String host) {
		return host != null && UNSUPPORTED_HOSTS.contains(host.toLowerCase(Locale.ROOT));
	}

	/**
	 * Parses and validates the URL shape without performing DNS or network I/O.
	 */
	public URI parseUrl(String rawUrl) {
		if (rawUrl == null || rawUrl.isBlank()) {
			throw new InvalidImportUrlException("Import URL is required");
		}
		final String trimmed = rawUrl.trim();
		if (trimmed.length() > 2_048) {
			throw new InvalidImportUrlException("Import URL is too long");
		}
		final URI uri;
		try {
			uri = new URI(trimmed);
		} catch (URISyntaxException ex) {
			throw new InvalidImportUrlException("Import URL is invalid");
		}
		validateShape(uri);
		return stripFragment(uri);
	}

	public FetchedExternalResource fetch(URI initial) {
		URI current = stripFragment(initial);
		for (int redirects = 0; ; redirects++) {
			final List<InetAddress> addresses = validateAllowedAndResolve(current);
			final ExternalHttpResponse response = this.transport.get(current, addresses, this.properties);
			final int status = response.statusCode();
			if (status / 100 == 3) {
				if (redirects >= this.properties.getMaxRedirects()) {
					throw new ImportUrlFetchFailedException("External deck redirected too many times");
				}
				final String location = response.location();
				if (location == null || location.isBlank()) {
					throw new ImportUrlFetchFailedException("External deck returned an invalid redirect");
				}
				final URI next;
				try {
					next = stripFragment(current.resolve(location.trim()));
				} catch (IllegalArgumentException ex) {
					throw new ImportUrlFetchFailedException("External deck returned an invalid redirect");
				}
				validateAllowedShapeOnly(next);
				current = next;
				continue;
			}
			if (status / 100 != 2) {
				throw new ImportUrlFetchFailedException("External deck could not be fetched");
			}
			final byte[] body = response.body() == null ? new byte[0] : response.body();
			if (body.length > this.properties.getMaxResponseBytes()) {
				throw new ImportUrlTooLargeException("External deck response is too large");
			}
			return new FetchedExternalResource(current, new String(body, StandardCharsets.UTF_8));
		}
	}

	private List<InetAddress> validateAllowedAndResolve(URI uri) {
		final String host = validateAllowedShapeOnly(uri);
		final List<InetAddress> addresses;
		try {
			addresses = this.addressResolver.resolve(host);
		} catch (UnknownHostException ex) {
			throw new ImportUrlFetchFailedException("External host could not be resolved");
		}
		if (addresses == null || addresses.isEmpty()) {
			throw new ImportUrlFetchFailedException("External host could not be resolved");
		}
		for (final InetAddress address : addresses) {
			if (!isPublicAddress(address)) {
				throw new InvalidImportUrlException("Import URL host is not allowed");
			}
		}
		return List.copyOf(addresses);
	}

	private String validateAllowedShapeOnly(URI uri) {
		validateShape(uri);
		final String host = uri.getHost().toLowerCase(Locale.ROOT);
		if (!this.properties.isAllowedHost(host)) {
			throw new InvalidImportUrlException("Import URL host is not allowed");
		}
		return host;
	}

	private static void validateShape(URI uri) {
		if (!uri.isAbsolute()) {
			throw new InvalidImportUrlException("Import URL is invalid");
		}
		if (!"https".equalsIgnoreCase(uri.getScheme())) {
			throw new InvalidImportUrlException("Import URL must use HTTPS");
		}
		if (uri.getRawUserInfo() != null) {
			throw new InvalidImportUrlException("Import URL must not contain credentials");
		}
		if (uri.getHost() == null) {
			throw new InvalidImportUrlException("Import URL is invalid");
		}
		if (uri.getPort() != -1 && uri.getPort() != 443) {
			throw new InvalidImportUrlException("Import URL uses a disallowed port");
		}
	}

	private static URI stripFragment(URI uri) {
		if (uri.getRawFragment() == null) {
			return uri;
		}
		final String raw = uri.toString();
		return URI.create(raw.substring(0, raw.indexOf('#')));
	}

	static boolean isPublicAddress(InetAddress address) {
		if (address == null) {
			return false;
		}
		if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
				|| address.isSiteLocalAddress() || address.isMulticastAddress()) {
			return false;
		}
		if (address instanceof Inet4Address) {
			return isPublicIpv4(address.getAddress());
		}
		return isPublicIpv6(address.getAddress());
	}

	private static boolean isPublicIpv4(byte[] bytes) {
		final long value = ((long) (bytes[0] & 0xff) << 24) | ((long) (bytes[1] & 0xff) << 16)
				| ((long) (bytes[2] & 0xff) << 8) | (long) (bytes[3] & 0xff);
		for (final Cidr cidr : BLOCKED_IPV4) {
			if (cidr.contains(value)) {
				return false;
			}
		}
		return true;
	}

	private static boolean isPublicIpv6(byte[] bytes) {
		if (Arrays.equals(Arrays.copyOf(bytes, 12), IPV4_MAPPED_PREFIX)) {
			return false;
		}
		final long prefix = ((long) (bytes[0] & 0xff) << 8) | (long) (bytes[1] & 0xff);
		for (final Cidr cidr : BLOCKED_IPV6_PREFIX) {
			if (cidr.contains(prefix)) {
				return false;
			}
		}
		if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0 && bytes[3] == 0) {
			return false; // Teredo transition addresses.
		}
		if (bytes[0] == 0x20 && bytes[1] == 0x01 && bytes[2] == 0x0d && bytes[3] == (byte) 0xb8) {
			return false; // Documentation prefix.
		}
		if (bytes[0] == 0x00 && bytes[1] == 0x64 && bytes[2] == (byte) 0xff && bytes[3] == (byte) 0x9b
				&& (allZero(bytes, 4, 12) || (bytes[4] == 0 && bytes[5] == 1))) {
			return false; // NAT64 can encode non-public IPv4 destinations.
		}
		if (allZero(bytes, 0, 12)) {
			return false; // Deprecated IPv4-compatible transition form.
		}
		return true;
	}

	private static boolean allZero(byte[] bytes, int from, int to) {
		for (int index = from; index < to; index++) {
			if (bytes[index] != 0) {
				return false;
			}
		}
		return true;
	}

	private record Cidr(long network, long mask) {

		static Cidr v4(int a, int b, int c, int d, int prefix) {
			final long address = ((long) a << 24) | ((long) b << 16) | ((long) c << 8) | (long) d;
			final long mask = prefix == 0 ? 0L : (0xffffffffL << (32 - prefix)) & 0xffffffffL;
			return new Cidr(address & mask, mask);
		}

		boolean contains(long value) {
			return (value & this.mask) == this.network;
		}
	}

	public record FetchedExternalResource(URI finalUri, String body) {
	}
}
