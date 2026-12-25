package com.deckbuilder.mtgdeckbuilder.application.tagging;

import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunSummary;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class TaggingBatchServiceTest {
	@Test
	void dryRunProcessesOutputWithoutAllocatingSnapshotsRunsOrItems() {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingRunWriter writer = mock(TaggingRunWriter.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
		final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);
		final TaggingModelRequest modelRequest = new TaggingModelRequest("0.2", UUID.randomUUID(), null,
				List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(), "normal", List.of(new TaggingVocabularyEntry(
						UUID.randomUUID(), "treasure", "effect", "Treasure", "Creates Treasure.", true)));
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingBatchService service = new TaggingBatchService(
				source, vocabulary, writer, client, history, validator);
		org.mockito.Mockito.when(client.provider()).thenReturn("fake");
		org.mockito.Mockito.when(client.model()).thenReturn("fake-model");
		org.mockito.Mockito.when(vocabulary.current(false))
				.thenReturn(new TaggingVocabularySnapshot(null, "b".repeat(64), modelRequest.vocabulary()));
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(card));
		org.mockito.Mockito.when(client.generate(modelRequest)).thenReturn("{\"fake\":true}");
		org.mockito.Mockito.when(validator.validate("{\"fake\":true}", modelRequest))
				.thenReturn(new com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput(
						modelRequest.oracleId(), null,
						List.of(new com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput.TaggingAssignment(
								modelRequest.vocabulary().getFirst().id(), "medium", "high",
								"Front: Create a Treasure token.")),
						false, null, List.of()));

		final TaggingRunSummary summary = service.execute(new TaggingRunRequest("pilot", true, 1, null));

		assertThat(summary.processed()).isEqualTo(1);
		assertThat(summary.proposed()).isEqualTo(1);
		assertThat(summary.abstained()).isZero();
		assertThat(summary.runId()).isNull();
		verify(vocabulary).current(false);
		verify(writer, never()).startRun(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
		verify(writer, never()).writeOutput(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any());
		verify(writer, never()).writeFailure(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any());
	}

	@Test
	void incrementalSkipsOnlyMatchingSuccessfulHistory() {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingRunWriter writer = mock(TaggingRunWriter.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
		final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		org.mockito.Mockito.when(client.provider()).thenReturn("fake");
		org.mockito.Mockito.when(client.model()).thenReturn("fake-model");
		org.mockito.Mockito.when(vocabulary.current(false)).thenReturn(snapshot);
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(card));
		org.mockito.Mockito.when(history.latestSuccessful()).thenReturn(java.util.Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null),
				new TaggingPriorResult("proposed", card.contentFingerprint(), "fake", "fake-model",
						"0.2", snapshot.fingerprint())));

		final TaggingRunSummary summary = new TaggingBatchService(
				source, vocabulary, writer, client, history, validator)
				.execute(new TaggingRunRequest("incremental", true, null, null));

		assertThat(summary.skipped()).isEqualTo(1);
		assertThat(summary.processed()).isZero();
		org.mockito.Mockito.verify(client, never()).generate(org.mockito.ArgumentMatchers.any());
	}

	@Test
	void failedProviderItemIsSanitizedAndDoesNotStopFollowingCards() {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingRunWriter writer = mock(TaggingRunWriter.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
		final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);
		final TaggingModelRequest firstRequest = request();
		final TaggingModelRequest nextRequest = new TaggingModelRequest("0.2", UUID.randomUUID(), null,
				firstRequest.faces(), firstRequest.keywords(), firstRequest.layout(), firstRequest.vocabulary());
		final TaggingCardInput first = new TaggingCardInput(firstRequest, "a".repeat(64));
		final TaggingCardInput next = new TaggingCardInput(nextRequest, "b".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(firstRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fake", "model",
				"0.2", 1, snapshot.fingerprint());
		org.mockito.Mockito.when(client.provider()).thenReturn("fake");
		org.mockito.Mockito.when(client.model()).thenReturn("model");
		org.mockito.Mockito.when(vocabulary.current(true)).thenReturn(snapshot);
		org.mockito.Mockito.when(writer.startRun(org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(run);
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(first, next));
		org.mockito.Mockito.when(client.generate(firstRequest)).thenThrow(new IllegalStateException("secret payload"));
		org.mockito.Mockito.when(client.generate(nextRequest)).thenReturn("valid response");
		org.mockito.Mockito.when(validator.validate("valid response", nextRequest))
				.thenReturn(new com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput(
						nextRequest.oracleId(), null, List.of(), true, null, List.of()));

		final TaggingRunSummary summary = new TaggingBatchService(
				source, vocabulary, writer, client, history, validator)
				.execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.failed()).isEqualTo(1);
		assertThat(summary.abstained()).isEqualTo(1);
		org.mockito.Mockito.verify(writer).writeFailure(run, first, "MODEL_UNAVAILABLE");
		org.mockito.Mockito.verify(writer).writeOutput(run, next,
				new com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput(
						nextRequest.oracleId(), null, List.of(), true, null, List.of()));
		org.mockito.Mockito.verify(writer).finishRun(org.mockito.ArgumentMatchers.eq(run),
				org.mockito.ArgumentMatchers.eq(2), org.mockito.ArgumentMatchers.eq(0),
				org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(1),
				org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.anyLong());
	}

	@Test
	void disabledClientFailsBeforeReadingVocabularyOrWriting() {
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		org.mockito.Mockito.when(client.provider()).thenReturn("disabled");

		final TaggingBatchService service = new TaggingBatchService(
				mock(TaggingCardSource.class), vocabulary, mock(TaggingRunWriter.class),
				client, mock(TaggingHistoryReader.class), mock(TaggingOutputValidator.class));

		assertThatThrownBy(() -> service.execute(new TaggingRunRequest("pilot", true, 1, null)))
				.isInstanceOf(TaggingClientDisabledException.class)
				.hasMessage("TAGGING_CLIENT_DISABLED");
		org.mockito.Mockito.verifyNoInteractions(vocabulary);

		final DisabledTaggingModelClient disabled = new DisabledTaggingModelClient();
		assertThat(disabled.provider()).isEqualTo("disabled");
		assertThat(disabled.model()).isEqualTo("disabled");
		assertThatThrownBy(() -> disabled.generate(request()))
				.isInstanceOf(TaggingClientDisabledException.class);
	}

	@Test
	void validationAndPersistenceFailuresAreSanitizedAndDoNotStopLaterCards() {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingRunWriter writer = mock(TaggingRunWriter.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
		final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);
		final TaggingModelRequest validationRequest = request();
		final TaggingModelRequest persistenceRequest = request();
		final TaggingModelRequest successRequest = request();
		final TaggingCardInput validationCard = new TaggingCardInput(validationRequest, "a".repeat(64));
		final TaggingCardInput persistenceCard = new TaggingCardInput(persistenceRequest, "b".repeat(64));
		final TaggingCardInput successCard = new TaggingCardInput(successRequest, "c".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(validationRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "full", "fixture", "model",
				"0.2", 1, snapshot.fingerprint());
		final var output = new com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput(
				successRequest.oracleId(), null, List.of(), true, null, List.of());
		org.mockito.Mockito.when(client.provider()).thenReturn("fixture");
		org.mockito.Mockito.when(client.model()).thenReturn("model");
		org.mockito.Mockito.when(vocabulary.current(true)).thenReturn(snapshot);
		org.mockito.Mockito.when(writer.startRun(org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(run);
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(validationCard, persistenceCard, successCard));
		org.mockito.Mockito.when(client.generate(validationRequest)).thenReturn("invalid");
		org.mockito.Mockito.when(client.generate(persistenceRequest)).thenReturn("persistence failure");
		org.mockito.Mockito.when(client.generate(successRequest)).thenReturn("valid");
		org.mockito.Mockito.when(validator.validate("invalid", validationRequest))
				.thenThrow(new TaggingOutputValidationException());
		org.mockito.Mockito.when(validator.validate("persistence failure", persistenceRequest)).thenReturn(output);
		org.mockito.Mockito.when(validator.validate("valid", successRequest)).thenReturn(output);
		org.mockito.Mockito.doThrow(new IllegalStateException("secret persistence details"))
				.when(writer).writeFailure(org.mockito.ArgumentMatchers.eq(run),
						org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
		org.mockito.Mockito.doThrow(new IllegalStateException("secret persistence details"))
				.when(writer).writeOutput(run, persistenceCard, output);

		final TaggingRunSummary summary = new TaggingBatchService(
				source, vocabulary, writer, client, history, validator)
				.execute(new TaggingRunRequest("full", false, null, null));

		assertThat(summary.processed()).isEqualTo(3);
		assertThat(summary.failed()).isEqualTo(2);
		assertThat(summary.abstained()).isEqualTo(1);
		org.mockito.Mockito.verify(writer).writeFailure(run, validationCard, "INVALID_MODEL_OUTPUT");
		org.mockito.Mockito.verify(writer).writeFailure(run, persistenceCard, "PERSISTENCE_FAILED");
		org.mockito.Mockito.verify(writer).writeOutput(run, successCard, output);
		org.mockito.Mockito.verify(writer).finishRun(org.mockito.ArgumentMatchers.eq(run),
				org.mockito.ArgumentMatchers.eq(3), org.mockito.ArgumentMatchers.eq(0),
				org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(1),
				org.mockito.ArgumentMatchers.eq(2), org.mockito.ArgumentMatchers.anyLong());
	}

	@Test
	void persistedIncrementalRunWritesSkippedHistoryAndFinishesWithSkippedCount() {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingRunWriter writer = mock(TaggingRunWriter.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
		final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		final TaggingRunContext run = new TaggingRunContext(UUID.randomUUID(), "incremental", "fake", "fake-model",
				"0.2", 1, snapshot.fingerprint());
		org.mockito.Mockito.when(client.provider()).thenReturn("fake");
		org.mockito.Mockito.when(client.model()).thenReturn("fake-model");
		org.mockito.Mockito.when(vocabulary.current(true)).thenReturn(snapshot);
		org.mockito.Mockito.when(writer.startRun(org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(run);
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(card));
		org.mockito.Mockito.when(history.latestSuccessful()).thenReturn(java.util.Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null),
				new TaggingPriorResult("proposed", card.contentFingerprint(), "fake", "fake-model",
						"0.2", snapshot.fingerprint())));

		final TaggingRunSummary summary = new TaggingBatchService(
				source, vocabulary, writer, client, history, validator)
				.execute(new TaggingRunRequest("incremental", false, null, null));

		assertThat(summary.skipped()).isEqualTo(1);
		org.mockito.Mockito.verify(writer).writeSkipped(run, card);
		org.mockito.Mockito.verify(client, never()).generate(org.mockito.ArgumentMatchers.any());
		org.mockito.Mockito.verify(writer).finishRun(org.mockito.ArgumentMatchers.eq(run),
				org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(1),
				org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(0),
				org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.anyLong());
	}

	@Test
	void dryRunProviderFailureRecordsCounterWithoutAttemptingPersistence() {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingRunWriter writer = mock(TaggingRunWriter.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		org.mockito.Mockito.when(client.provider()).thenReturn("fixture");
		org.mockito.Mockito.when(client.model()).thenReturn("model");
		org.mockito.Mockito.when(vocabulary.current(false)).thenReturn(snapshot(modelRequest));
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(card));
		org.mockito.Mockito.when(client.generate(modelRequest)).thenThrow(new IllegalStateException("secret"));

		final TaggingRunSummary summary = new TaggingBatchService(
				source, vocabulary, writer, client, mock(TaggingHistoryReader.class),
				mock(TaggingOutputValidator.class))
				.execute(new TaggingRunRequest("pilot", true, 1, null));

		assertThat(summary.failed()).isEqualTo(1);
		verify(writer, never()).writeFailure(org.mockito.ArgumentMatchers.any(),
				org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
	}

	@Test
	void incrementalReprocessesFailedOrChangedCardAndPipelineVersions() {
		final TaggingPriorResult matching = new TaggingPriorResult(
				"proposed", "a".repeat(64), "fake", "fake-model", "0.2", "b".repeat(64));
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
			assertThat(executeIncremental(prior).processed()).isEqualTo(1);
		}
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

	private static TaggingRunSummary executeIncremental(TaggingPriorResult prior) {
		final TaggingCardSource source = mock(TaggingCardSource.class);
		final TaggingVocabularyService vocabulary = mock(TaggingVocabularyService.class);
		final TaggingModelClient client = mock(TaggingModelClient.class);
		final TaggingModelRequest modelRequest = request();
		final TaggingCardInput card = new TaggingCardInput(modelRequest, "a".repeat(64));
		final TaggingVocabularySnapshot snapshot = snapshot(modelRequest);
		org.mockito.Mockito.when(client.provider()).thenReturn("fake");
		org.mockito.Mockito.when(client.model()).thenReturn("fake-model");
		org.mockito.Mockito.when(vocabulary.current(false)).thenReturn(snapshot);
		org.mockito.Mockito.when(source.load(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
				.thenReturn(List.of(card));
		final TaggingHistoryReader history = mock(TaggingHistoryReader.class);
		org.mockito.Mockito.when(history.latestSuccessful()).thenReturn(java.util.Map.of(
				new TaggingIdentity(modelRequest.oracleId(), null), prior));
		org.mockito.Mockito.when(client.generate(modelRequest)).thenReturn("valid");
		final TaggingOutputValidator validator = mock(TaggingOutputValidator.class);
		org.mockito.Mockito.when(validator.validate("valid", modelRequest))
				.thenReturn(new com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput(
						modelRequest.oracleId(), null, List.of(), true, null, List.of()));

		return new TaggingBatchService(source, vocabulary, mock(TaggingRunWriter.class),
				client, history, validator).execute(new TaggingRunRequest("incremental", true, null, null));
	}
}
