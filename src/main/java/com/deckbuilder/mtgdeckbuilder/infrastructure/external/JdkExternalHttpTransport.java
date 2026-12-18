package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlFetchFailedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlTooLargeException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;

/**
 * JDK HttpClient transport with redirects disabled and a hard response cap.
 * Network errors, timeouts and oversized bodies become stable business errors.
 */
@Component
public class JdkExternalHttpTransport implements ExternalHttpTransport {

	private static final int BUFFER_SIZE = 8_192;

	@Override
	public ExternalHttpResponse get(URI uri, ExternalImportProperties properties) {
		final HttpClient client = HttpClient.newBuilder()
			.connectTimeout(properties.getConnectTimeout())
			.followRedirects(HttpClient.Redirect.NEVER)
			.build();
		final HttpRequest request = HttpRequest.newBuilder(uri)
			.timeout(properties.getReadTimeout())
			.header("Accept", "application/json, text/plain;q=0.9")
			.header("User-Agent", "MTGDeckbuilder/1.0")
			.GET()
			.build();
		try {
			final HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
			final int status = response.statusCode();
			final String location = response.headers().firstValue("Location").orElse(null);
			if (status / 100 != 2) {
				try (InputStream ignored = response.body()) {
					return new ExternalHttpResponse(status, location, new byte[0]);
				}
			}
			final long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
			if (contentLength > properties.getMaxResponseBytes()) {
				try (InputStream ignored = response.body()) {
					throw new ImportUrlTooLargeException("External deck response is too large");
				}
			}
			final byte[] body;
			try (InputStream stream = response.body()) {
				body = readCapped(stream, properties.getMaxResponseBytes());
			}
			return new ExternalHttpResponse(status, location, body);
		} catch (ImportUrlTooLargeException ex) {
			throw ex;
		} catch (HttpTimeoutException ex) {
			throw new ImportUrlFetchFailedException("External deck request timed out");
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new ImportUrlFetchFailedException("External deck request was interrupted");
		} catch (IOException | IllegalArgumentException ex) {
			throw new ImportUrlFetchFailedException("Could not fetch the external deck");
		}
	}

	private static byte[] readCapped(InputStream stream, int maxBytes) throws IOException {
		final ByteArrayOutputStream output = new ByteArrayOutputStream();
		final byte[] buffer = new byte[BUFFER_SIZE];
		int total = 0;
		int read;
		while ((read = stream.read(buffer)) != -1) {
			total += read;
			if (total > maxBytes) {
				throw new ImportUrlTooLargeException("External deck response is too large");
			}
			output.write(buffer, 0, read);
		}
		return output.toByteArray();
	}
}
