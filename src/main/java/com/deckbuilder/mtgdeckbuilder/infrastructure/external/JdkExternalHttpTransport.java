package com.deckbuilder.mtgdeckbuilder.infrastructure.external;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlFetchFailedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlTooLargeException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import jakarta.annotation.PreDestroy;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Reusable Apache HTTP transport that pins requests to the fetcher's validated DNS answers.
 */
@Component
public class JdkExternalHttpTransport implements ExternalHttpTransport {

	private static final int BUFFER_SIZE = 8_192;
	private static final ScheduledExecutorService DEADLINE_EXECUTOR =
			Executors.newSingleThreadScheduledExecutor(task -> {
				final Thread thread = new Thread(task, "external-import-deadline");
				thread.setDaemon(true);
				return thread;
			});

	private final PinnedDnsResolver dnsResolver = new PinnedDnsResolver();
	private final CloseableHttpClient client = HttpClients.custom()
		.setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
			.setDnsResolver(this.dnsResolver)
			.setMaxConnTotal(32)
			.setMaxConnPerRoute(8)
			.build())
		.disableAutomaticRetries()
		.disableRedirectHandling()
		.build();

	@Override
	public ExternalHttpResponse get(URI uri, List<InetAddress> validatedAddresses,
			ExternalImportProperties properties) {
		final HttpGet request = new HttpGet(uri);
		request.setHeader("Accept", "application/json, text/plain;q=0.9");
		request.setHeader("User-Agent", "MTGDeckbuilder/1.0");
		final RequestConfig requestConfig = RequestConfig.custom()
			.setConnectTimeout(timeout(properties.getConnectTimeout()))
			.setConnectionRequestTimeout(timeout(properties.getConnectTimeout()))
			.setResponseTimeout(timeout(properties.getReadTimeout()))
			.setHardCancellationEnabled(true)
			.build();
		final HttpClientContext context = HttpClientContext.create();
		context.setRequestConfig(requestConfig);
		final long connectTimeoutMillis = saturatedMillis(properties.getConnectTimeout());
		final long readTimeoutMillis = saturatedMillis(properties.getReadTimeout());
		final long requestDeadlineMillis = connectTimeoutMillis > Long.MAX_VALUE - readTimeoutMillis
				? Long.MAX_VALUE : connectTimeoutMillis + readTimeoutMillis;
		final AtomicBoolean timedOut = new AtomicBoolean();
		final ScheduledFuture<?> deadline = DEADLINE_EXECUTOR.schedule(() -> {
			timedOut.set(true);
			request.cancel();
		}, requestDeadlineMillis, TimeUnit.MILLISECONDS);
		try {
			this.dnsResolver.pin(uri.getHost(), validatedAddresses);
			return this.client.execute(request, context, response -> {
				final int status = response.getCode();
				final String location = response.getFirstHeader("Location") == null
						? null : response.getFirstHeader("Location").getValue();
				if (status / 100 != 2) {
					return new ExternalHttpResponse(status, location, new byte[0]);
				}
				final var entity = response.getEntity();
				if (entity == null) {
					return new ExternalHttpResponse(status, location, new byte[0]);
				}
				if (entity.getContentLength() > properties.getMaxResponseBytes()) {
					throw new ImportUrlTooLargeException("External deck response is too large");
				}
				try (InputStream stream = entity.getContent()) {
					return new ExternalHttpResponse(status, location,
							readCapped(stream, properties.getMaxResponseBytes()));
				}
			});
		} catch (ImportUrlTooLargeException ex) {
			throw ex;
		} catch (SocketTimeoutException ex) {
			throw new ImportUrlFetchFailedException("External deck request timed out");
		} catch (IOException | RuntimeException ex) {
			if (Thread.currentThread().isInterrupted()) {
				Thread.currentThread().interrupt();
				throw new ImportUrlFetchFailedException("External deck request was interrupted");
			}
			if (timedOut.get()) {
				throw new ImportUrlFetchFailedException("External deck request timed out");
			}
			throw new ImportUrlFetchFailedException("Could not fetch the external deck");
		} finally {
			deadline.cancel(false);
			this.dnsResolver.clear();
		}
	}

	@PreDestroy
	void close() throws IOException {
		this.client.close();
	}

	private static byte[] readCapped(InputStream stream, int maxBytes) throws IOException {
		final ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(maxBytes, BUFFER_SIZE));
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

	private static Timeout timeout(Duration duration) {
		return Timeout.ofMilliseconds(Math.max(1L, saturatedMillis(duration)));
	}

	private static long saturatedMillis(Duration duration) {
		try {
			return duration.toMillis();
		} catch (ArithmeticException ex) {
			return Long.MAX_VALUE / 2;
		}
	}

	static final class PinnedDnsResolver implements DnsResolver {

		private final ThreadLocal<Resolution> current = new ThreadLocal<>();

		void pin(String host, List<InetAddress> addresses) {
			this.current.set(new Resolution(host, addresses.toArray(InetAddress[]::new)));
		}

		void clear() {
			this.current.remove();
		}

		@Override
		public InetAddress[] resolve(String host) throws UnknownHostException {
			final Resolution resolution = this.current.get();
			if (resolution == null || !resolution.host().equalsIgnoreCase(host)) {
				throw new UnknownHostException("No validated address for external host");
			}
			return resolution.addresses().clone();
		}

		@Override
		public String resolveCanonicalHostname(String host) throws UnknownHostException {
			resolve(host);
			return host;
		}

		private record Resolution(String host, InetAddress[] addresses) {
		}
	}
}
