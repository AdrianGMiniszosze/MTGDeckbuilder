package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;

import java.net.InetAddress;
import java.net.URI;
import java.util.List;

/**
 * Minimal one-hop HTTP transport. Redirects are returned to the fetcher so
 * each Location can be revalidated against the allowlist and SSRF rules.
 */
public interface ExternalHttpTransport {

	ExternalHttpResponse get(URI uri, List<InetAddress> validatedAddresses, ExternalImportProperties properties);
}
