package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResilientTaggingModelClientTest {
	private static final TaggingModelRequest REQUEST = new TaggingModelRequest("0.2", UUID.randomUUID(), null,
			List.of(new TaggingModelFace(0, "Front", "Gain a life.", "Sorcery")),
			List.of(), "normal", List.of());

	@Test
	void delegatesSuccessAndAccumulatesNullableUsage() {
		final AtomicInteger calls = new AtomicInteger();
		final TaggingModelClient delegate = client(request -> {
			calls.incrementAndGet();
			return new TaggingModelResponse("ok", 10L, 5L, new BigDecimal("0.20"));
		});

		try (ResilientTaggingModelClient adapter = adapter(delegate, properties())) {
			assertThat(adapter.provider()).isEqualTo("fake");
			assertThat(adapter.model()).isEqualTo("fake-model");
			assertThat(adapter.generate(REQUEST)).isEqualTo(new TaggingModelResponse("ok", 10L, 5L,
					new BigDecimal("0.20")));
			assertThat(adapter.inputTokens()).isEqualTo(10L);
			assertThat(adapter.outputTokens()).isEqualTo(5L);
			assertThat(adapter.estimatedCost()).isEqualByComparingTo("0.20");
			assertThat(calls).hasValue(1);
		}

		final TaggingModelClient withoutUsage = client(request -> new TaggingModelResponse("plain"));
		try (ResilientTaggingModelClient adapter = adapter(withoutUsage, properties())) {
			assertThat(adapter.generate(REQUEST).content()).isEqualTo("plain");
			assertThat(adapter.inputTokens()).isNull();
			assertThat(adapter.outputTokens()).isNull();
			assertThat(adapter.estimatedCost()).isNull();
		}
	}

	@Test
	void retriesRetryableProviderFailuresWithBackoffThenSucceeds() {
		final AtomicInteger calls = new AtomicInteger();
		final TaggingModelClient delegate = client(request -> {
			if (calls.incrementAndGet() < 3) {
				throw new TaggingProviderException("TRANSIENT", true);
			}
			return new TaggingModelResponse("ok");
		});
		final TaggingProviderProperties properties = properties();
		properties.setMaxRetries(2);
		properties.setInitialBackoff(Duration.ofMillis(1));
		properties.setMaxBackoff(Duration.ofMillis(2));

		try (ResilientTaggingModelClient adapter = adapter(delegate, properties)) {
			assertThat(adapter.generate(REQUEST).content()).isEqualTo("ok");
			assertThat(calls).hasValue(3);
		}
	}

	@Test
	void stopsAfterMaxRetriesAndDoesNotRetryNonRetryableFailures() {
		final AtomicInteger retryCalls = new AtomicInteger();
		final TaggingModelClient alwaysTransient = client(request -> {
			retryCalls.incrementAndGet();
			throw new TaggingProviderException("TRANSIENT", true);
		});
		final TaggingProviderProperties retryProperties = properties();
		retryProperties.setMaxRetries(2);
		retryProperties.setInitialBackoff(Duration.ZERO);
		retryProperties.setMaxBackoff(Duration.ZERO);
		try (ResilientTaggingModelClient adapter = adapter(alwaysTransient, retryProperties)) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingProviderException.class)
					.hasMessage("TRANSIENT");
			assertThat(retryCalls).hasValue(3);
		}

		final AtomicInteger nonRetryCalls = new AtomicInteger();
		final TaggingModelClient nonRetryable = client(request -> {
			nonRetryCalls.incrementAndGet();
			throw new TaggingProviderException("PERMANENT", false);
		});
		try (ResilientTaggingModelClient adapter = adapter(nonRetryable, properties())) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingProviderException.class)
					.hasMessage("PERMANENT");
			assertThat(nonRetryCalls).hasValue(1);
		}
	}

	@Test
	void timeoutIsTranslatedToRetryableProviderTimeoutAndProgrammingErrorsPassThrough() {
		final TaggingModelClient slow = client(request -> {
			try {
				Thread.sleep(250);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			return new TaggingModelResponse("late");
		});
		final TaggingProviderProperties timeoutProperties = properties();
		timeoutProperties.setTimeout(Duration.ofMillis(10));
		try (ResilientTaggingModelClient adapter = adapter(slow, timeoutProperties)) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingProviderTimeoutException.class)
					.hasMessage("PROVIDER_TIMEOUT");
		}

		final AtomicInteger runtimeCalls = new AtomicInteger();
		final TaggingModelClient broken = client(request -> {
			runtimeCalls.incrementAndGet();
			throw new IllegalArgumentException("bad bug");
		});
		try (ResilientTaggingModelClient adapter = adapter(broken, properties())) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(IllegalArgumentException.class)
					.hasMessage("bad bug");
			assertThat(runtimeCalls).hasValue(1);
		}

		final TaggingModelClient error = client(request -> {
			throw new AssertionError("fatal");
		});
		try (ResilientTaggingModelClient adapter = adapter(error, properties())) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingProviderException.class)
					.hasMessage("PROVIDER_FAILURE");
		}

		final TaggingModelClient nullResponse = client(request -> null);
		try (ResilientTaggingModelClient adapter = adapter(nullResponse, properties())) {
			assertThat(adapter.generate(REQUEST).content()).isEmpty();
		}
	}

	@Test
	void enforcesRequestTokenAndCostBudgets() {
		final AtomicInteger calls = new AtomicInteger();
		final TaggingModelClient delegate = client(request -> {
			calls.incrementAndGet();
			return new TaggingModelResponse("ok", 4L, 4L, new BigDecimal("0.50"));
		});
		final TaggingProviderProperties requestBudget = properties();
		requestBudget.setMaxRequests(1);
		try (ResilientTaggingModelClient adapter = adapter(delegate, requestBudget)) {
			assertThat(adapter.generate(REQUEST).content()).isEqualTo("ok");
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingBudgetExceededException.class)
					.hasMessage("PROVIDER_REQUEST_BUDGET");
			assertThat(calls).hasValue(1);
		}

		final TaggingProviderProperties tokenBudget = properties();
		tokenBudget.setMaxTotalTokens(7);
		try (ResilientTaggingModelClient adapter = adapter(delegate, tokenBudget)) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingBudgetExceededException.class)
					.hasMessage("PROVIDER_USAGE_BUDGET");
			assertThat(adapter.inputTokens()).isEqualTo(4L);
			assertThat(adapter.outputTokens()).isEqualTo(4L);
		}

		final TaggingProviderProperties costBudget = properties();
		costBudget.setMaxEstimatedCost(new BigDecimal("0.49"));
		try (ResilientTaggingModelClient adapter = adapter(delegate, costBudget)) {
			assertThatThrownBy(() -> adapter.generate(REQUEST))
					.isInstanceOf(TaggingBudgetExceededException.class)
					.hasMessage("PROVIDER_USAGE_BUDGET");
			assertThat(adapter.estimatedCost()).isEqualByComparingTo("0.50");
		}
	}

	@Test
	void boundsConcurrentProviderCalls() throws Exception {
		final AtomicInteger active = new AtomicInteger();
		final AtomicInteger maxActive = new AtomicInteger();
		final CountDownLatch entered = new CountDownLatch(2);
		final TaggingModelClient delegate = client(request -> {
			final int current = active.incrementAndGet();
			maxActive.accumulateAndGet(current, Math::max);
			entered.countDown();
			try {
				Thread.sleep(80);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			} finally {
				active.decrementAndGet();
			}
			return new TaggingModelResponse("ok");
		});
		final TaggingProviderProperties properties = properties();
		properties.setMaxConcurrency(1);
		properties.setTimeout(Duration.ofSeconds(2));
		try (ResilientTaggingModelClient adapter = adapter(delegate, properties);
				var pool = Executors.newFixedThreadPool(2)) {
			final var first = pool.submit(() -> adapter.generate(REQUEST));
			final var second = pool.submit(() -> adapter.generate(REQUEST));
			assertThat(first.get(3, TimeUnit.SECONDS).content()).isEqualTo("ok");
			assertThat(second.get(3, TimeUnit.SECONDS).content()).isEqualTo("ok");
			assertThat(entered.getCount()).isZero();
			assertThat(maxActive).hasValue(1);
		}
	}

	@Test
	void reportsInterruptionWhileWaitingForConcurrencyPermit() throws Exception {
		final CountDownLatch entered = new CountDownLatch(1);
		final CountDownLatch release = new CountDownLatch(1);
		final TaggingModelClient delegate = client(request -> {
			entered.countDown();
			try {
				release.await(2, TimeUnit.SECONDS);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			return new TaggingModelResponse("ok");
		});
		final TaggingProviderProperties properties = properties();
		properties.setMaxConcurrency(1);
		properties.setTimeout(Duration.ofSeconds(2));
		try (ResilientTaggingModelClient adapter = adapter(delegate, properties)) {
			final var first = Executors.newSingleThreadExecutor();
			try {
				final var firstFuture = first.submit(() -> adapter.generate(REQUEST));
				assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
				final java.util.concurrent.atomic.AtomicReference<Throwable> failure =
						new java.util.concurrent.atomic.AtomicReference<>();
				final java.util.concurrent.atomic.AtomicBoolean interrupted =
						new java.util.concurrent.atomic.AtomicBoolean();
				final Thread waiter = new Thread(() -> {
					try {
						adapter.generate(REQUEST);
					} catch (Throwable throwable) {
						failure.set(throwable);
						interrupted.set(Thread.currentThread().isInterrupted());
					}
				});
				waiter.start();
				Thread.sleep(100);
				waiter.interrupt();
				waiter.join(2000);
				assertThat(failure.get()).isInstanceOf(TaggingProviderException.class)
						.hasMessage("PROVIDER_INTERRUPTED");
				assertThat(interrupted).isTrue();
				release.countDown();
				assertThat(firstFuture.get(2, TimeUnit.SECONDS).content()).isEqualTo("ok");
			} finally {
				first.shutdownNow();
			}
		}
	}

	@Test
	void reportsInterruptionWhileWaitingForTheProviderFuture() throws Exception {
		final CountDownLatch entered = new CountDownLatch(1);
		final TaggingModelClient delegate = client(request -> {
			entered.countDown();
			try {
				Thread.sleep(2000);
			} catch (InterruptedException exception) {
				Thread.currentThread().interrupt();
			}
			return new TaggingModelResponse("late");
		});
		final TaggingProviderProperties properties = properties();
		properties.setTimeout(Duration.ofSeconds(5));
		try (ResilientTaggingModelClient adapter = adapter(delegate, properties)) {
			final java.util.concurrent.atomic.AtomicReference<Throwable> failure =
					new java.util.concurrent.atomic.AtomicReference<>();
			final java.util.concurrent.atomic.AtomicBoolean interrupted =
					new java.util.concurrent.atomic.AtomicBoolean();
			final Thread caller = new Thread(() -> {
				try {
					adapter.generate(REQUEST);
				} catch (Throwable throwable) {
					failure.set(throwable);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			caller.start();
			assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
			caller.interrupt();
			caller.join(2000);
			assertThat(failure.get()).isInstanceOf(TaggingProviderException.class)
					.hasMessage("PROVIDER_INTERRUPTED");
			assertThat(interrupted).isTrue();
		}
	}

	@Test
	void reportsInterruptionDuringRetryBackoff() throws Exception {
		final CountDownLatch entered = new CountDownLatch(1);
		final TaggingModelClient delegate = client(request -> {
			entered.countDown();
			throw new TaggingProviderException("TRANSIENT", true);
		});
		final TaggingProviderProperties properties = properties();
		properties.setMaxRetries(1);
		properties.setInitialBackoff(Duration.ofSeconds(10));
		properties.setMaxBackoff(Duration.ofSeconds(10));
		try (ResilientTaggingModelClient adapter = adapter(delegate, properties)) {
			final java.util.concurrent.atomic.AtomicReference<Throwable> failure =
					new java.util.concurrent.atomic.AtomicReference<>();
			final java.util.concurrent.atomic.AtomicBoolean interrupted =
					new java.util.concurrent.atomic.AtomicBoolean();
			final Thread caller = new Thread(() -> {
				try {
					adapter.generate(REQUEST);
				} catch (Throwable throwable) {
					failure.set(throwable);
					interrupted.set(Thread.currentThread().isInterrupted());
				}
			});
			caller.start();
			assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
			Thread.sleep(100);
			caller.interrupt();
			caller.join(2000);
			assertThat(failure.get()).isInstanceOf(TaggingProviderException.class)
					.hasMessage("PROVIDER_INTERRUPTED");
			assertThat(interrupted).isTrue();
		}
	}

	@Test
	void rejectsInvalidProviderProperties() {
		assertThatThrownBy(() -> new TaggingProviderProperties() {
			{
				setTimeout(Duration.ZERO);
				validate();
			}
		}).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties negativeRetries = properties();
		negativeRetries.setMaxRetries(-1);
		assertThatThrownBy(negativeRetries::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties negativeBackoff = properties();
		negativeBackoff.setInitialBackoff(Duration.ofMillis(-1));
		assertThatThrownBy(negativeBackoff::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties order = properties();
		order.setInitialBackoff(Duration.ofSeconds(2));
		order.setMaxBackoff(Duration.ofSeconds(1));
		assertThatThrownBy(order::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties concurrency = properties();
		concurrency.setMaxConcurrency(0);
		assertThatThrownBy(concurrency::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties requests = properties();
		requests.setMaxRequests(0);
		assertThatThrownBy(requests::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties tokens = properties();
		tokens.setMaxTotalTokens(0);
		assertThatThrownBy(tokens::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties cost = properties();
		cost.setMaxEstimatedCost(BigDecimal.ZERO);
		assertThatThrownBy(cost::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties nullCost = properties();
		nullCost.setMaxEstimatedCost(null);
		assertThatThrownBy(nullCost::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties nullTimeout = properties();
		nullTimeout.setTimeout(null);
		assertThatThrownBy(nullTimeout::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties negativeTimeout = properties();
		negativeTimeout.setTimeout(Duration.ofMillis(-1));
		assertThatThrownBy(negativeTimeout::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties nullInitialBackoff = properties();
		nullInitialBackoff.setInitialBackoff(null);
		assertThatThrownBy(nullInitialBackoff::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties nullMaxBackoff = properties();
		nullMaxBackoff.setMaxBackoff(null);
		assertThatThrownBy(nullMaxBackoff::validate).isInstanceOf(IllegalArgumentException.class);
		final TaggingProviderProperties negativeMaxBackoff = properties();
		negativeMaxBackoff.setMaxBackoff(Duration.ofMillis(-1));
		assertThatThrownBy(negativeMaxBackoff::validate).isInstanceOf(IllegalArgumentException.class);
		assertThat(new TaggingProviderProperties().getTimeout()).isEqualTo(Duration.ofSeconds(30));
	}

	private static TaggingProviderProperties properties() {
		final TaggingProviderProperties properties = new TaggingProviderProperties();
		properties.setMaxRetries(0);
		properties.setInitialBackoff(Duration.ZERO);
		properties.setMaxBackoff(Duration.ZERO);
		properties.setTimeout(Duration.ofSeconds(2));
		return properties;
	}

	private static ResilientTaggingModelClient adapter(TaggingModelClient delegate,
			TaggingProviderProperties properties) {
		return new ResilientTaggingModelClient(delegate, properties);
	}

	private static TaggingModelClient client(
			java.util.function.Function<TaggingModelRequest, TaggingModelResponse> generate) {
		return new TaggingModelClient() {
			@Override
			public String provider() {
				return "fake";
			}

			@Override
			public String model() {
				return "fake-model";
			}

			@Override
			public TaggingModelResponse generate(TaggingModelRequest request) {
				return generate.apply(request);
			}
		};
	}
}
