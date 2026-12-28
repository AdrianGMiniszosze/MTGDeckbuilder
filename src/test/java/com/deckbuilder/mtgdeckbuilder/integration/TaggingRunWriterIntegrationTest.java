package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardCursor;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardInput;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunCompletion;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunContext;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunWriter;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingVocabularySnapshot;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingVocabularySnapshotRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularySnapshotEntity;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelFace;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingModelRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingVocabularyEntry;
import com.deckbuilder.mtgdeckbuilder.model.tagging.ValidatedTaggingOutput;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TaggingRunWriterIntegrationTest extends PostgresIntegrationTest {
	@Autowired
	private TaggingRunWriter writer;
	@Autowired
	private TaggingVocabularySnapshotRepository snapshotRepository;
	@Autowired
	private TaggingRunItemRepository itemRepository;
	@Autowired
	private TagRecommendationRepository recommendationRepository;
	@Autowired
	private TaggingRunRepository runRepository;
	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void persistsIndependentCardOutputAndSupersedesOnlyOldPendingRecommendation() throws Exception {
		final UUID oracleId = UUID.randomUUID();
		final UUID tagId = UUID.randomUUID();
		final var entry = new TaggingVocabularyEntry(tagId, "treasure", "effect", "Treasure",
				"Creates Treasure.", true);
		final var snapshotEntity = new TaggingVocabularySnapshotEntity();
		snapshotEntity.setFingerprint(UUID.randomUUID().toString().replace("-", "").repeat(2));
		snapshotEntity.setSnapshot(this.objectMapper.readTree("[]"));
		snapshotEntity.setCreatedAt(OffsetDateTime.now());
		final var savedSnapshot = this.snapshotRepository.saveAndFlush(snapshotEntity);
		final var vocabulary = new TaggingVocabularySnapshot(savedSnapshot.getVersion(),
				savedSnapshot.getFingerprint(), List.of(entry));
		final var modelRequest = new TaggingModelRequest("0.2", oracleId, null,
				List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(), "normal", List.of(entry));
		final var card = new TaggingCardInput(modelRequest, "b".repeat(64));
		final var output = new ValidatedTaggingOutput(oracleId, null,
				List.of(new ValidatedTaggingOutput.TaggingAssignment(
						tagId, "medium", "high", "Front: Create a Treasure token.")),
				false, null, List.of());
		final TaggingRunRequest runRequest = new TaggingRunRequest("full", false, null, null);

		final TaggingRunContext firstRun = this.writer.startRun(runRequest, vocabulary, "fake", "fixture");
		this.writer.writeOutput(firstRun, card, output);
		final TaggingRunContext secondRun = this.writer.startRun(runRequest, vocabulary, "fake", "fixture");
		this.writer.writeOutput(secondRun, card, output);

		assertThat(this.itemRepository.findAll()).filteredOn(item ->
				firstRun.runId().equals(item.getRunId()) || secondRun.runId().equals(item.getRunId()))
				.hasSize(2).allSatisfy(item -> assertThat(item.getOutcome()).isEqualTo("proposed"));
		assertThat(this.recommendationRepository.findAll()).filteredOn(row ->
				row.getOracleId().equals(oracleId) && row.getTagId().equals(tagId))
				.extracting(row -> row.getStatus())
				.containsExactlyInAnyOrder("superseded", "pending");
	}

	@Test
	void supersedesRemovedAndAbstainedTagsAndPersistsCheckpointAndUsage() throws Exception {
		final UUID oracleId = UUID.randomUUID();
		final UUID otherOracleId = UUID.randomUUID();
		final UUID tagA = UUID.randomUUID();
		final UUID tagB = UUID.randomUUID();
		final UUID otherTag = UUID.randomUUID();
		final var entry = new TaggingVocabularyEntry(tagA, "treasure", "effect", "Treasure",
				"Creates Treasure.", true);
		final var snapshotEntity = new TaggingVocabularySnapshotEntity();
		snapshotEntity.setFingerprint(UUID.randomUUID().toString().replace("-", "").repeat(2));
		snapshotEntity.setSnapshot(this.objectMapper.readTree("[]"));
		snapshotEntity.setCreatedAt(OffsetDateTime.now());
		final var savedSnapshot = this.snapshotRepository.saveAndFlush(snapshotEntity);
		final var vocabulary = new TaggingVocabularySnapshot(savedSnapshot.getVersion(),
				savedSnapshot.getFingerprint(), List.of(entry));
		final var card = new TaggingCardInput(new TaggingModelRequest("0.2", oracleId, null,
				List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(), "normal", List.of(entry)), "b".repeat(64));
		final var otherCard = new TaggingCardInput(new TaggingModelRequest("0.2", otherOracleId, null,
				List.of(new TaggingModelFace(0, "Front", "Create a Treasure token.", "Sorcery")),
				List.of(), "normal", List.of(entry)), "e".repeat(64));
		final var assignmentA = new ValidatedTaggingOutput.TaggingAssignment(
				tagA, "medium", "high", "Front: Create a Treasure token.");
		final var assignmentB = new ValidatedTaggingOutput.TaggingAssignment(
				tagB, "weak", "medium", "Front: Create a Treasure token.");
		final var otherAssignment = new ValidatedTaggingOutput.TaggingAssignment(
				otherTag, "weak", "medium", "Front: Create a Treasure token.");
		final TaggingRunRequest runRequest = new TaggingRunRequest("full", false, null, null);
		final TaggingRunContext firstRun = this.writer.startRun(runRequest, vocabulary, "fake", "fixture");
		this.writer.writeOutput(firstRun, card, new ValidatedTaggingOutput(oracleId, null,
				List.of(assignmentA, assignmentB), false, null, List.of()));
		this.writer.writeOutput(firstRun, otherCard, new ValidatedTaggingOutput(otherOracleId, null,
				List.of(otherAssignment), false, null, List.of()));
		final TaggingRunContext secondRun = this.writer.startRun(runRequest, vocabulary, "fake", "fixture");
		this.writer.writeOutput(secondRun, card, new ValidatedTaggingOutput(oracleId, null,
				List.of(assignmentA), false, null, List.of()));
		final TaggingRunContext thirdRun = this.writer.startRun(runRequest, vocabulary, "fake", "fixture");
		this.writer.writeOutput(thirdRun, card, new ValidatedTaggingOutput(oracleId, null,
				List.of(), true, "No tag defensible.", List.of()));

		assertThat(this.recommendationRepository.findAll())
				.filteredOn(row -> row.getOracleId().equals(oracleId))
				.extracting(row -> row.getStatus())
				.containsExactlyInAnyOrder("superseded", "superseded", "superseded");
		assertThat(this.recommendationRepository.findAll())
				.filteredOn(row -> row.getOracleId().equals(otherOracleId))
				.extracting(row -> row.getStatus())
				.containsExactly("pending");

		final var cursor = new TaggingCardCursor(oracleId, 99L);
		this.writer.updateCheckpoint(firstRun, cursor);
		assertThat(this.writer.readCheckpoint(firstRun.runId())).isEqualTo(cursor);
		this.writer.finishRun(firstRun, new TaggingRunCompletion("completed", null, 1, 0, 2, 0, 0,
				123, 10L, 5L, new BigDecimal("0.50")));
		final var stored = this.runRepository.findById(firstRun.runId()).orElseThrow();
		assertThat(stored.getStatus()).isEqualTo("completed");
		assertThat(stored.getErrorCode()).isNull();
		assertThat(stored.getInputTokens()).isEqualTo(10L);
		assertThat(stored.getOutputTokens()).isEqualTo(5L);
		assertThat(stored.getEstimatedCost()).isEqualByComparingTo("0.50");
		assertThat(stored.getCheckpointOracleId()).isEqualTo(oracleId);
		assertThat(stored.getCheckpointCardId()).isEqualTo(99L);
	}
}
