package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;

import java.net.URI;

/**
 * Minimal one-hop HTTP transport. Redirects are returned to the fetcher so
 * each Location can be revalidated against the allowlist and SSRF rules.
 */
public interface ExternalHttpTransport {

	ExternalHttpResponse get(URI uri, ExternalImportProperties properties);
}
