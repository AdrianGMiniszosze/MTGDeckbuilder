package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelResponse;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaggingBatchServiceTest {
	private final TaggingCardSource source = mock(TaggingCardSource.class);
	private final TaggingVocabularyReader vocabulary = mock(TaggingVocabularyReader.class);
	private final TaggingRunWriter writer = mock(TaggingRunWriter.class);
	private final TaggingModelClient client = mock(TaggingModelClient.class);
	private final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
	private final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);

	private TaggingBatchService service() {
		return service(providerProperties());
	}

	private TaggingBatchService service(TaggingProviderProperties properties) {
		return new TaggingBatchService(source, vocabulary, writer, client, history, validator, properties,
				allowRunLock());
	}

	private static TaggingRunLock allowRunLock() {
		return () -> Optional.of(() -> {
		});
	}

	private static TaggingProviderProperties providerProperties() {
		final TaggingProviderProperties properties = new TaggingProviderProperties();
		properties.setMaxRetries(0);
		properties.setInitialBackoff(Duration.ZERO);
		properties.setMaxBackoff(Duration.ZERO);
		properties.setMaxConcurrency(1);
		return properties;
	}

	private void provider() {
		when(client.provider()).thenReturn("fake");
		when(client.model()).thenReturn("fake-model");
	}

	private void page(TaggingCardInput... cards) {
		when(source.loadPage(any(), any(), any(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(cards), null, false));
	}

	@Test
	void dryRunCountsWouldBeProcessedAndSkippedCardsWithoutProviderCallsOrWrites() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingModelRequest skippedRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingCardInput skippedCard = new TaggingCardInput(skippedRequest, "c".repeat(64));
		when(vocabulary.current(false)).thenReturn(snapshot(modelRequest));
		page(card, skippedCard);
		when(history.latestSuccessful(anyCollection())).thenReturn(Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null),
				new TaggingPriorResult("proposed", card.contentFingerprint(), "fake", "fake-model",
						"0.2", snapshot(modelRequest).fingerprint()),
				new TaggingIdentity(skippedRequest.oracleId(), null),
				new TaggingPriorResult("proposed", "d".repeat(64), "fake", "fake-model",
						"0.2", snapshot(skippedRequest).fingerprint())));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("incremental", true, 2, null));

		assertThat(summary.processed()).isEqualTo(1);
		assertThat(summary.skipped()).isEqualTo(1);
		assertThat(summary.proposed()).isZero();
		assertThat(summary.runId()).isNull();
		assertThat(summary.inputTokens()).isNull();
		assertThat(summary.estimatedCost()).isNull();
		verify(vocabulary).current(false);
		verify(client, never()).generate(any());
		verify(writer, never()).startRun(any(), any(), any(), any());
		verify(writer, never()).writeOutput(any(), any(), any());
		verify(writer, never()).writeFailure(any(), any(), any());
		verify(writer, never()).writeSkipped(any(), any());
		verify(writer, never()).finishRun(any(), any());
	}

	@Test
	void incrementalSkipsOnlyMatchingSuccessfulHistoryAndQueriesHistoryPerPage() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		when(vocabulary.current(false)).thenReturn(snapshot);
		page(card);
		when(history.latestSuccessful(anyCollection())).thenReturn(Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null),
				new TaggingPriorResult("proposed", card.contentFingerprint(), "fake", "fake-model",
						"0.2", snapshot.fingerprint())));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("incremental", true, null, null));

		assertThat(summary.skipped()).isEqualTo(1);
		assertThat(summary.processed()).isZero();
		verify(history).latestSuccessful(List.of(new TaggingIdentity(modelRequest.oracleId(), null)));
		verify(client, never()).generate(any());
	}

	@Test
	void providerFailureIsSanitizedPerCardAndPartialFailuresKeepRunCompleted() {
		provider();
		final TaggingModelRequest firstRequest = request();
		final TaggingModelRequest nextRequest = request();
		final TaggingCardInput first = new TaggingCardInput(firstRequest, "a".repeat(64));
		final TaggingCardInput next = new TaggingCardInput(nextRequest, "b".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(firstRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		page(first, next);
		when(client.generate(firstRequest)).thenThrow(new TaggingProviderException("PROVIDER_ERROR", false));
		when(client.generate(nextRequest)).thenReturn(new TaggingModelResponse("valid response"));
		final var abstention = new ValidatedTaggingOutput(nextRequest.oracleId(), null, List.of(), true, null,
				List.of());
		when(validator.validate("valid response", nextRequest)).thenReturn(abstention);

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.failed()).isEqualTo(1);
		assertThat(summary.abstained()).isEqualTo(1);
		verify(writer).writeFailure(run, first, "MODEL_UNAVAILABLE");
		verify(writer).writeOutput(run, next, abstention);
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("completed");
			assertThat(result.errorCode()).isNull();
			assertThat(result.processed()).isEqualTo(2);
			assertThat(result.failed()).isEqualTo(1);
			assertThat(result.abstained()).isEqualTo(1);
		});
	}

	@Test
	void disabledClientFailsBeforeReadingVocabularyOrWriting() {
		final TaggingVocabularyReader untouchedVocabulary = mock(TaggingVocabularyReader.class);
		final TaggingModelClient disabledClient = mock(TaggingModelClient.class);
		when(disabledClient.provider()).thenReturn("disabled");

		final TaggingBatchService disabledService = new TaggingBatchService(
				mock(TaggingCardSource.class), untouchedVocabulary, mock(TaggingRunWriter.class),
				disabledClient, mock(TaggingHistoryReader.class), mock(TaggingOutputValidator.class),
				providerProperties(), allowRunLock());

		assertThatThrownBy(() -> disabledService.execute(new TaggingRunRequest("pilot", true, 1, null)))
				.isInstanceOf(TaggingClientDisabledException.class)
				.hasMessage("TAGGING_CLIENT_DISABLED");
		verify(untouchedVocabulary, never()).current(any(Boolean.class));

		final DisabledTaggingModelClient disabled = new DisabledTaggingModelClient();
		assertThat(disabled.provider()).isEqualTo("disabled");
		assertThat(disabled.model()).isEqualTo("disabled");
		assertThatThrownBy(() -> disabled.generate(request()))
				.isInstanceOf(TaggingClientDisabledException.class);
	}

	@Test
	void rejectsSecondConcurrentRunBeforeReadingCatalogCallingProviderOrWriting() throws Exception {
		final TaggingCardSource firstSource = mock(TaggingCardSource.class);
		final TaggingVocabularyReader firstVocabulary = mock(TaggingVocabularyReader.class);
		final TaggingRunWriter firstWriter = mock(TaggingRunWriter.class);
		final TaggingModelClient firstClient = mock(TaggingModelClient.class);
		final TaggingHistoryReader firstHistory = mock(TaggingHistoryReader.class);
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(firstClient.provider()).thenReturn("fake");
		when(firstClient.model()).thenReturn("fake-model");
		when(firstVocabulary.current(true)).thenReturn(snapshot);
		when(firstWriter.startRun(any(), any(), any(), any())).thenReturn(run);
		when(firstSource.loadPage(any(), any(), isNull(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(card), null, false));
		final CountDownLatch entered = new CountDownLatch(1);
		final CountDownLatch release = new CountDownLatch(1);
		when(firstClient.generate(modelRequest)).thenAnswer(invocation -> {
			entered.countDown();
			release.await(2, TimeUnit.SECONDS);
			return new TaggingModelResponse(abstention(modelRequest.oracleId()));
		});
		final AtomicBoolean held = new AtomicBoolean();
		final TaggingRunLock singleRunLock = () -> {
			if (held.compareAndSet(false, true)) {
				return Optional.of(() -> held.set(false));
			}
			return Optional.empty();
		};

		final TaggingCardSource secondSource = mock(TaggingCardSource.class);
		final TaggingVocabularyReader secondVocabulary = mock(TaggingVocabularyReader.class);
		final TaggingRunWriter secondWriter = mock(TaggingRunWriter.class);
		final TaggingModelClient secondClient = mock(TaggingModelClient.class);
		final TaggingHistoryReader secondHistory = mock(TaggingHistoryReader.class);
		when(secondClient.provider()).thenReturn("fake");
		when(secondClient.model()).thenReturn("fake-model");
		final TaggingBatchService firstService = new TaggingBatchService(firstSource, firstVocabulary,
				firstWriter, firstClient, firstHistory, new TaggingOutputValidator(), providerProperties(),
				singleRunLock);
		final TaggingBatchService secondService = new TaggingBatchService(secondSource, secondVocabulary,
				secondWriter, secondClient, secondHistory, new TaggingOutputValidator(), providerProperties(),
				singleRunLock);
		final AtomicReference<TaggingRunSummary> firstResult = new AtomicReference<>();
		final AtomicReference<Throwable> firstFailure = new AtomicReference<>();
		final Thread firstThread = new Thread(() -> {
			try {
				firstResult.set(firstService.execute(new TaggingRunRequest("full", false, null, null)));
			} catch (Throwable throwable) {
				firstFailure.set(throwable);
			}
		});
		firstThread.start();
		try {
			assertThat(entered.await(2, TimeUnit.SECONDS)).isTrue();
			assertThatThrownBy(() -> secondService.execute(new TaggingRunRequest("full", false, null, null)))
					.isInstanceOf(TaggingRunInProgressException.class)
					.hasMessage("TAGGING_RUN_IN_PROGRESS");

			verify(secondVocabulary, never()).current(anyBoolean());
			verify(secondSource, never()).loadPage(any(), any(), any(), anyInt());
			verify(secondWriter, never()).startRun(any(), any(), any(), any());
			verify(secondWriter, never()).writeOutput(any(), any(), any());
			verify(secondWriter, never()).writeFailure(any(), any(), any());
			verify(secondWriter, never()).finishRun(any(), any());
			verify(secondClient, never()).generate(any());
		} finally {
			release.countDown();
			firstThread.join(3000);
		}

		assertThat(firstFailure.get()).isNull();
		assertThat(firstResult.get()).isNotNull();
		assertThat(firstResult.get().processed()).isEqualTo(1);
		assertThat(firstResult.get().abstained()).isEqualTo(1);
		assertThat(held.get()).isFalse();
		verify(firstWriter).writeOutput(eq(run), any(), any());
	}

	@Test
	void validationAndPersistenceFailuresAreSanitizedAndDoNotStopLaterCards() {
		provider();
		final TaggingModelRequest validationRequest = request();
		final TaggingModelRequest persistenceRequest = request();
		final TaggingModelRequest successRequest = request();
		final TaggingCardInput validationCard = new TaggingCardInput(validationRequest, "a".repeat(64));
		final TaggingCardInput persistenceCard = new TaggingCardInput(persistenceRequest, "b".repeat(64));
		final TaggingCardInput successCard = new TaggingCardInput(successRequest, "c".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(validationRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fixture", "model",
				"0.2", 1, snapshot.fingerprint());
		final var output = new ValidatedTaggingOutput(successRequest.oracleId(), null, List.of(), true, null,
				List.of());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		page(validationCard, persistenceCard, successCard);
		when(client.generate(validationRequest)).thenReturn(new TaggingModelResponse("invalid"));
		when(client.generate(persistenceRequest)).thenReturn(new TaggingModelResponse("persistence failure"));
		when(client.generate(successRequest)).thenReturn(new TaggingModelResponse("valid"));
		when(validator.validate("invalid", validationRequest)).thenThrow(new TaggingOutputValidationException());
		when(validator.validate("persistence failure", persistenceRequest)).thenReturn(output);
		when(validator.validate("valid", successRequest)).thenReturn(output);
		org.mockito.Mockito.doThrow(new IllegalStateException("secret persistence details"))
				.when(writer).writeFailure(eq(run), any(), any());
		org.mockito.Mockito.doThrow(new IllegalStateException("secret persistence details"))
				.when(writer).writeOutput(run, persistenceCard, output);

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.processed()).isEqualTo(3);
		assertThat(summary.failed()).isEqualTo(2);
		assertThat(summary.abstained()).isEqualTo(1);
		verify(writer).writeFailure(run, validationCard, "INVALID_MODEL_OUTPUT");
		verify(writer).writeFailure(run, persistenceCard, "PERSISTENCE_FAILED");
		verify(writer).writeOutput(run, successCard, output);
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("completed");
			assertThat(result.processed()).isEqualTo(3);
			assertThat(result.failed()).isEqualTo(2);
		});
	}

	@Test
	void persistedIncrementalRunWritesSkippedHistoryCheckpointAndFinishes() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "incremental", "fake",
				"fake-model", "0.2", 1, snapshot.fingerprint());
		final var cursor = new TaggingCardCursor(modelRequest.oracleId(), 42L);
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), isNull(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(card), cursor, false));
		when(history.latestSuccessful(anyCollection())).thenReturn(Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null),
				new TaggingPriorResult("proposed", card.contentFingerprint(), "fake", "fake-model",
						"0.2", snapshot.fingerprint())));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("incremental", false, null, null));

		assertThat(summary.skipped()).isEqualTo(1);
		verify(writer).writeSkipped(run, card);
		verify(writer).updateCheckpoint(run, cursor);
		verify(client, never()).generate(any());
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("completed");
			assertThat(result.skipped()).isEqualTo(1);
			assertThat(result.processed()).isZero();
		});
	}

	@Test
	void incrementalReprocessesFailedOrChangedCardAndPipelineVersions() {
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingPriorResult matching = new TaggingPriorResult(
				"proposed", "a".repeat(64), "fake", "fake-model", "0.2", snapshot.fingerprint());
		final List<TaggingPriorResult> priorResults = List.of(
				new TaggingPriorResult("failed", matching.contentFingerprint(), matching.provider(),
						matching.model(), matching.playbookVersion(), matching.vocabularyFingerprint()),
				new TaggingPriorResult("proposed", "c".repeat(64), matching.provider(),
						matching.model(), matching.playbookVersion(), matching.vocabularyFingerprint()),
				new TaggingPriorResult("proposed", matching.contentFingerprint(), "other",
						matching.model(), matching.playbookVersion(), matching.vocabularyFingerprint()),
				new TaggingPriorResult("proposed", matching.contentFingerprint(), matching.provider(),
						"other", matching.playbookVersion(), matching.vocabularyFingerprint()),
				new TaggingPriorResult("proposed", matching.contentFingerprint(), matching.provider(),
						matching.model(), "other", matching.vocabularyFingerprint()),
				new TaggingPriorResult("proposed", matching.contentFingerprint(), matching.provider(),
						matching.model(), matching.playbookVersion(), "c".repeat(64)));

		for (final TaggingPriorResult prior : priorResults) {
			runIncrementalWithPrior(modelRequest, card, snapshot, prior);
		}
	}

	private void runIncrementalWithPrior(TaggingModelRequest modelRequest, TaggingCardInput card,
			TaggingVocabularySnapshot snapshot, TaggingPriorResult prior) {
		final TaggingCardSource localSource = mock(TaggingCardSource.class);
		final TaggingVocabularyReader localVocabulary = mock(TaggingVocabularyReader.class);
		final TaggingRunWriter localWriter = mock(TaggingRunWriter.class);
		final TaggingModelClient localClient = mock(TaggingModelClient.class);
		final TaggingHistoryReader localHistory = mock(TaggingHistoryReader.class);
		final TaggingOutputValidator localValidator = mock(TaggingOutputValidator.class);
		when(localClient.provider()).thenReturn("fake");
		when(localClient.model()).thenReturn("fake-model");
		when(localVocabulary.current(anyBoolean())).thenReturn(snapshot);
		when(localSource.loadPage(any(), any(), any(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(card), null, false));
		when(localHistory.latestSuccessful(anyCollection())).thenReturn(Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null), prior));
		when(localClient.generate(modelRequest)).thenReturn(new TaggingModelResponse("valid"));
		when(localValidator.validate("valid", modelRequest))
				.thenReturn(new ValidatedTaggingOutput(modelRequest.oracleId(), null, List.of(), true, null,
						List.of()));

		final TaggingRunSummary summary = new TaggingBatchService(localSource, localVocabulary, localWriter,
				localClient, localHistory, localValidator, providerProperties(), allowRunLock())
				.execute(new TaggingRunRequest("incremental", false, null, null));

		assertThat(summary.processed()).isEqualTo(1);
	}

	@Test
	void streamsMultiplePagesAndPersistsCheckpointAfterEachPage() {
		provider();
		final TaggingModelRequest firstRequest = request();
		final TaggingModelRequest secondRequest = request();
		final TaggingCardInput first = new TaggingCardInput(firstRequest, "a".repeat(64));
		final TaggingCardInput second = new TaggingCardInput(secondRequest, "b".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(firstRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		final var firstCursor = new TaggingCardCursor(firstRequest.oracleId(), 10L);
		final var secondCursor = new TaggingCardCursor(secondRequest.oracleId(), 20L);
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), isNull(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(first), firstCursor, true));
		when(source.loadPage(any(), any(), eq(firstCursor), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(second), secondCursor, false));
		when(client.generate(firstRequest)).thenReturn(new TaggingModelResponse("first"));
		when(client.generate(secondRequest)).thenReturn(new TaggingModelResponse("second"));
		final var firstOutput = new ValidatedTaggingOutput(firstRequest.oracleId(), null, List.of(), true, null,
				List.of());
		final var secondOutput = new ValidatedTaggingOutput(secondRequest.oracleId(), null, List.of(), true, null,
				List.of());
		when(validator.validate("first", firstRequest)).thenReturn(firstOutput);
		when(validator.validate("second", secondRequest)).thenReturn(secondOutput);

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.processed()).isEqualTo(2);
		assertThat(summary.abstained()).isEqualTo(2);
		verify(writer).writeOutput(run, first, firstOutput);
		verify(writer).writeOutput(run, second, secondOutput);
		verify(writer).updateCheckpoint(run, firstCursor);
		verify(writer).updateCheckpoint(run, secondCursor);
		verify(source).loadPage(any(), any(), eq(firstCursor), anyInt());
		assertThat(completion()).satisfies(result -> assertThat(result.status()).isEqualTo("completed"));
	}

	@Test
	void resumeRunIdStartsFromPersistedCheckpoint() {
		provider();
		final UUID previousRunId = UUID.randomUUID();
		final TaggingModelRequest modelRequest = request();
		final var checkpoint = new TaggingCardCursor(UUID.randomUUID(), 7L);
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.readCheckpoint(previousRunId)).thenReturn(checkpoint);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), eq(checkpoint), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(), null, false));

		final TaggingRunSummary summary = service().execute(
				new TaggingRunRequest("full", false, null, null, previousRunId));

		assertThat(summary.processed()).isZero();
		verify(writer).readCheckpoint(previousRunId);
		verify(source).loadPage(any(), any(), eq(checkpoint), eq(TaggingBatchService.PAGE_SIZE));
		assertThat(completion()).satisfies(result -> assertThat(result.status()).isEqualTo("completed"));
	}

	@Test
	void limitCapsCardsAcrossPagesEvenWhenSourceReportsMore() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "pilot", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		final var cursor = new TaggingCardCursor(modelRequest.oracleId(), 10L);
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), isNull(), eq(1)))
				.thenReturn(new TaggingCardPage(List.of(card), cursor, true));
		when(client.generate(modelRequest)).thenReturn(new TaggingModelResponse("valid"));
		when(validator.validate("valid", modelRequest))
				.thenReturn(new ValidatedTaggingOutput(modelRequest.oracleId(), null, List.of(), true, null,
						List.of()));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("pilot", false, 1, null));

		assertThat(summary.processed()).isEqualTo(1);
		verify(source).loadPage(any(), any(), isNull(), eq(1));
		verify(writer).updateCheckpoint(run, cursor);
	}

	@Test
	void parallelProcessingUsesMaxConcurrencyAndKeepsAccountingDeterministic() {
		final TaggingProviderProperties properties = providerProperties();
		properties.setMaxConcurrency(2);
		properties.setTimeout(Duration.ofSeconds(2));
		final AtomicInteger inFlight = new AtomicInteger();
		final AtomicInteger maxInFlight = new AtomicInteger();
		final CyclicBarrier barrier = new CyclicBarrier(2);
		final TaggingModelClient parallelClient = new TaggingModelClient() {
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
				final int active = inFlight.incrementAndGet();
				maxInFlight.accumulateAndGet(active, Math::max);
				try {
					barrier.await(2, TimeUnit.SECONDS);
					Thread.sleep(10);
				} catch (InterruptedException exception) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("Concurrent provider interrupted", exception);
				} catch (Exception exception) {
					throw new IllegalStateException("Concurrent provider barrier failed", exception);
				} finally {
					inFlight.decrementAndGet();
				}
				return new TaggingModelResponse(abstention(request.oracleId()), 2L, 1L, new BigDecimal("0.05"));
			}
		};
		final TaggingCardInput first = new TaggingCardInput(request(), "1".repeat(64));
		final TaggingCardInput second = new TaggingCardInput(request(), "2".repeat(64));
		final TaggingCardInput third = new TaggingCardInput(request(), "3".repeat(64));
		final TaggingCardInput fourth = new TaggingCardInput(request(), "4".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(first.request());
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		final var cursor = new TaggingCardCursor(fourth.request().oracleId(), 44L);
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), isNull(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(first, second, third, fourth), cursor, false));

		final TaggingBatchService parallelService = new TaggingBatchService(source, vocabulary, writer,
				parallelClient, history, new TaggingOutputValidator(), properties, allowRunLock());
		final TaggingRunSummary summary = parallelService.execute(new TaggingRunRequest("full", false, null, null));

		assertThat(maxInFlight).hasValue(2);
		assertThat(inFlight).hasValue(0);
		assertThat(summary.processed()).isEqualTo(4);
		assertThat(summary.skipped()).isZero();
		assertThat(summary.proposed()).isZero();
		assertThat(summary.abstained()).isEqualTo(4);
		assertThat(summary.failed()).isZero();
		assertThat(summary.inputTokens()).isEqualTo(8L);
		assertThat(summary.outputTokens()).isEqualTo(4L);
		assertThat(summary.estimatedCost()).isEqualByComparingTo("0.20");
		verify(writer, org.mockito.Mockito.times(4)).writeOutput(eq(run), any(), any());
		verify(writer).updateCheckpoint(run, cursor);
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("completed");
			assertThat(result.processed()).isEqualTo(4);
			assertThat(result.abstained()).isEqualTo(4);
			assertThat(result.failed()).isZero();
			assertThat(result.inputTokens()).isEqualTo(8L);
			assertThat(result.outputTokens()).isEqualTo(4L);
			assertThat(result.estimatedCost()).isEqualByComparingTo("0.20");
		});
	}

	@Test
	void awaitTranslatesInterruptedAndNonRuntimeWorkerFailures() throws Exception {
		final java.util.concurrent.Future<TaggingBatchService.ModelCallResult> interrupted =
				mock(java.util.concurrent.Future.class);
		when(interrupted.get()).thenThrow(new InterruptedException("stop"));
		try {
			assertThatThrownBy(() -> TaggingBatchService.await(interrupted))
					.isInstanceOf(IllegalStateException.class)
					.hasMessage("TAGGING_RUN_INTERRUPTED");
			assertThat(Thread.currentThread().isInterrupted()).isTrue();
		} finally {
			Thread.interrupted();
		}

		final java.util.concurrent.Future<TaggingBatchService.ModelCallResult> nonRuntime =
				mock(java.util.concurrent.Future.class);
		when(nonRuntime.get()).thenThrow(new ExecutionException("failed", new AssertionError("fatal worker")));
		assertThatThrownBy(() -> TaggingBatchService.await(nonRuntime))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("TAGGING_WORKER_FAILED")
				.hasCauseInstanceOf(AssertionError.class);

		final FutureTask<TaggingBatchService.ModelCallResult> failedTask =
				new FutureTask<>(() -> {
					throw new IllegalArgumentException("programming bug");
				});
		failedTask.run();
		assertThatThrownBy(() -> TaggingBatchService.await(failedTask))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessage("programming bug");
	}

	@Test
	void programmingErrorsAbortAndMarkRunFailedWithoutProviderItemFailure() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		page(card);
		when(client.generate(modelRequest)).thenThrow(new IllegalStateException("programming bug"));

		assertThatThrownBy(() -> service().execute(new TaggingRunRequest("full", false, null, null)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("programming bug");

		verify(writer, never()).writeFailure(any(), any(), any());
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("failed");
			assertThat(result.errorCode()).isEqualTo("INTERNAL_ERROR");
			assertThat(result.failed()).isZero();
		});
	}

	@Test
	void cardSourceFailureAbortsAndMarksRunFailedWithSourceErrorCode() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), any(), anyInt())).thenThrow(new IllegalStateException("db down"));

		assertThatThrownBy(() -> service().execute(new TaggingRunRequest("full", false, null, null)))
				.isInstanceOf(IllegalStateException.class);

		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("failed");
			assertThat(result.errorCode()).isEqualTo("CARD_SOURCE_FAILED");
		});
	}

	@Test
	void allCardsFailedMarksRunFailedWithAllCardsFailedCode() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		page(card);
		when(client.generate(modelRequest)).thenThrow(new TaggingProviderException("PROVIDER_ERROR", false));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.failed()).isEqualTo(1);
		verify(writer).writeFailure(run, card, "MODEL_UNAVAILABLE");
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("failed");
			assertThat(result.errorCode()).isEqualTo("ALL_CARDS_FAILED");
		});
	}

	@Test
	void budgetExceededStopsRunAndMarksItFailed() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput first = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingCardInput second = new TaggingCardInput(request(), "b".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		page(first, second);
		when(client.generate(modelRequest)).thenThrow(new TaggingBudgetExceededException("PROVIDER_REQUEST_BUDGET"));

		assertThatThrownBy(() -> service().execute(new TaggingRunRequest("full", false, null, null)))
				.isInstanceOf(TaggingBudgetExceededException.class);

		verify(client).generate(modelRequest);
		verify(client, never()).generate(second.request());
		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("failed");
			assertThat(result.errorCode()).isEqualTo("BUDGET_EXCEEDED");
			assertThat(result.failed()).isEqualTo(1);
		});
	}

	@Test
	void providerUsageIsReportedInSummaryAndPersistedCompletion() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		page(card);
		when(client.generate(modelRequest)).thenReturn(new TaggingModelResponse("valid", 12L, 4L,
				new BigDecimal("0.25")));
		when(validator.validate("valid", modelRequest))
				.thenReturn(new ValidatedTaggingOutput(modelRequest.oracleId(), null,
						List.of(new ValidatedTaggingOutput.TaggingAssignment(
								modelRequest.vocabulary().getFirst().id(), "medium", "high",
								"Front: Create a Treasure token.")),
						false, null, List.of()));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.proposed()).isEqualTo(1);
		assertThat(summary.abstained()).isZero();
		assertThat(summary.inputTokens()).isEqualTo(12L);
		assertThat(summary.outputTokens()).isEqualTo(4L);
		assertThat(summary.estimatedCost()).isEqualByComparingTo("0.25");
		assertThat(completion()).satisfies(result -> {
			assertThat(result.inputTokens()).isEqualTo(12L);
			assertThat(result.outputTokens()).isEqualTo(4L);
			assertThat(result.estimatedCost()).isEqualByComparingTo("0.25");
		});
	}

	@Test
	void providerFailureWithoutPersistedRunContextDoesNotAttemptItemPersistence() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		when(vocabulary.current(true)).thenReturn(snapshot(modelRequest));
		when(writer.startRun(any(), any(), any(), any())).thenReturn(null);
		page(card);
		when(client.generate(modelRequest)).thenThrow(new TaggingProviderException("PROVIDER_ERROR", false));

		final TaggingRunSummary summary = service().execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.failed()).isEqualTo(1);
		assertThat(summary.runId()).isNull();
		verify(writer, never()).writeFailure(any(), any(), any());
		verify(writer, never()).finishRun(any(), any());
	}

	@Test
	void checkpointPersistenceFailureAbortsAndMarksRunFailed() {
		provider();
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		final var cursor = new TaggingCardCursor(modelRequest.oracleId(), 10L);
		when(vocabulary.current(true)).thenReturn(snapshot);
		when(writer.startRun(any(), any(), any(), any())).thenReturn(run);
		when(source.loadPage(any(), any(), any(), anyInt()))
				.thenReturn(new TaggingCardPage(List.of(card), cursor, false));
		when(client.generate(modelRequest)).thenReturn(new TaggingModelResponse("valid"));
		when(validator.validate("valid", modelRequest))
				.thenReturn(new ValidatedTaggingOutput(modelRequest.oracleId(), null, List.of(), true, null,
						List.of()));
		org.mockito.Mockito.doThrow(new IllegalStateException("checkpoint write failed"))
				.when(writer).updateCheckpoint(run, cursor);

		assertThatThrownBy(() -> service().execute(new TaggingRunRequest("full", false, null, null)))
				.isInstanceOf(IllegalStateException.class);

		assertThat(completion()).satisfies(result -> {
			assertThat(result.status()).isEqualTo("failed");
			assertThat(result.errorCode()).isEqualTo("PERSISTENCE_FAILED");
		});
	}

	private TaggingRunCompletion completion() {
		final ArgumentCaptor<TaggingRunCompletion> completion = ArgumentCaptor.forClass(TaggingRunCompletion.class);
		verify(this.writer).finishRun(any(), completion.capture());
		return completion.getValue();
	}

	private static String abstention(UUID oracleId) {
		return """
				{"playbook_version":"0.2","card_identity":{"oracle_id":"%s","card_id":null},
				 "assignments":[],"abstain":true,"review_note":null,"vocabulary_gaps":[]}
				""".formatted(oracleId);
	}

	private static TaggingModelRequest request() {
		return new TaggingModelRequest("0.2", UUID.randomUUID(), null,
				List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(), "normal", List.of(new TaggingVocabularyEntry(
						UUID.randomUUID(), "treasure", "effect", "Treasure", "Creates Treasure.", true)));
	}

	private static TaggingVocabularySnapshot snapshot(TaggingModelRequest request) {
		return new TaggingVocabularySnapshot(1L, "b".repeat(64), request.vocabulary());
	}
}
