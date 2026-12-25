package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardInput;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunContext;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingRunWriter;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingVocabularySnapshot;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggingRunItemRepository;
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
}
