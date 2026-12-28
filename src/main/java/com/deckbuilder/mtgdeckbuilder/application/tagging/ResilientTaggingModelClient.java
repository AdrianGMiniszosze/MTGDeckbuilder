package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Per-run provider adapter applying timeout, bounded concurrency, retries with
 * exponential backoff and a usage budget. Provider failures are translated to
 * {@link TaggingProviderException}; programming errors propagate untouched.
 */
public class ResilientTaggingModelClient implements TaggingModelClient, AutoCloseable {
	private final TaggingModelClient delegate;
	private final TaggingProviderProperties properties;
	private final Semaphore concurrency;
	private final ExecutorService executor;
	private final AtomicLong requests = new AtomicLong();
	private long inputTokens;
	private long outputTokens;
	private BigDecimal estimatedCost = BigDecimal.ZERO;
	private boolean sawInputTokens;
	private boolean sawOutputTokens;
	private boolean sawEstimatedCost;

	public ResilientTaggingModelClient(TaggingModelClient delegate, TaggingProviderProperties properties) {
		this.delegate = Objects.requireNonNull(delegate, "delegate");
		this.properties = Objects.requireNonNull(properties, "properties");
		this.properties.validate();
		this.concurrency = new Semaphore(this.properties.getMaxConcurrency(), true);
		this.executor = Executors.newVirtualThreadPerTaskExecutor();
	}

	@Override
	public String provider() {
		return this.delegate.provider();
	}

	@Override
	public String model() {
		return this.delegate.model();
	}

	@Override
	public TaggingModelResponse generate(TaggingModelRequest request) {
		final Duration initialBackoff = this.properties.getInitialBackoff();
		long backoffMillis = initialBackoff.toMillis();
		final long maxBackoffMillis = this.properties.getMaxBackoff().toMillis();
		for (int attempt = 0; ; attempt++) {
			if (this.requests.incrementAndGet() > this.properties.getMaxRequests()) {
				throw new TaggingBudgetExceededException("PROVIDER_REQUEST_BUDGET");
			}
			try {
				final TaggingModelResponse response = invokeOnce(request);
				recordUsage(response);
				if (exceedsBudget()) {
					throw new TaggingBudgetExceededException("PROVIDER_USAGE_BUDGET");
				}
				return response;
			} catch (TaggingProviderException exception) {
				if (!exception.retryable() || attempt >= this.properties.getMaxRetries()) {
					throw exception;
				}
				if (backoffMillis > 0) {
					sleep(backoffMillis);
				}
				backoffMillis = Math.min(backoffMillis == 0 ? 0 : backoffMillis * 2, maxBackoffMillis);
			}
		}
	}

	private TaggingModelResponse invokeOnce(TaggingModelRequest request) {
		try {
			this.concurrency.acquire();
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new TaggingProviderException("PROVIDER_INTERRUPTED", false);
		}
		try {
			final Future<TaggingModelResponse> future = this.executor.submit(() -> this.delegate.generate(request));
			try {
				final TaggingModelResponse response = future.get(this.properties.getTimeout().toMillis(),
						TimeUnit.MILLISECONDS);
				return response == null ? new TaggingModelResponse("") : response;
			} catch (TimeoutException exception) {
				future.cancel(true);
				throw new TaggingProviderTimeoutException("PROVIDER_TIMEOUT");
			} catch (ExecutionException exception) {
				final Throwable cause = exception.getCause();
				if (cause instanceof TaggingProviderException providerException) {
					throw providerException;
				}
				if (cause instanceof RuntimeException runtimeException) {
					throw runtimeException;
				}
				throw new TaggingProviderException("PROVIDER_FAILURE", false);
			} catch (InterruptedException exception) {
				future.cancel(true);
				Thread.currentThread().interrupt();
				throw new TaggingProviderException("PROVIDER_INTERRUPTED", false);
			}
		} finally {
			this.concurrency.release();
		}
	}

	private void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			throw new TaggingProviderException("PROVIDER_INTERRUPTED", false);
		}
	}

	private synchronized void recordUsage(TaggingModelResponse response) {
		if (response.inputTokens() != null) {
			this.inputTokens += response.inputTokens();
			this.sawInputTokens = true;
		}
		if (response.outputTokens() != null) {
			this.outputTokens += response.outputTokens();
			this.sawOutputTokens = true;
		}
		if (response.estimatedCost() != null) {
			this.estimatedCost = this.estimatedCost.add(response.estimatedCost());
			this.sawEstimatedCost = true;
		}
	}

	private synchronized boolean exceedsBudget() {
		return this.inputTokens + this.outputTokens > this.properties.getMaxTotalTokens()
				|| this.estimatedCost.compareTo(this.properties.getMaxEstimatedCost()) > 0;
	}

	public synchronized Long inputTokens() {
		return this.sawInputTokens ? this.inputTokens : null;
	}

	public synchronized Long outputTokens() {
		return this.sawOutputTokens ? this.outputTokens : null;
	}

	public synchronized BigDecimal estimatedCost() {
		return this.sawEstimatedCost ? this.estimatedCost : null;
	}

	@Override
	public void close() {
		this.executor.close();
	}
}
