package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingHistoryReader;
import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class TaggingHistoryIntegrationTest extends PostgresIntegrationTest {
	@Autowired
	private TaggingHistoryReader history;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void readsMostRecentOracleAndFallbackResultsWithProviderAndVocabularyFingerprints() {
		final Long vocabularyVersion = this.jdbc.queryForObject("""
				INSERT INTO tagging_vocabulary_snapshots(fingerprint, snapshot, created_at)
				VALUES (?, '[]'::jsonb, now()) RETURNING version
				""", Long.class, "a".repeat(64));
		final UUID oracleId = UUID.randomUUID();
		final UUID fallbackRunId = UUID.randomUUID();
		final UUID oracleRunId = UUID.randomUUID();
		insertRun(fallbackRunId, vocabularyVersion, "fixture", "model-a", "2025-01-01 00:00:00+00");
		insertRun(oracleRunId, vocabularyVersion, "fixture", "model-b", "2025-02-01 00:00:00+00");
		insertItem(UUID.randomUUID(), fallbackRunId, oracleId, null, "proposed", null,
				"b".repeat(64), "2025-01-02 00:00:00+00");
		insertItem(UUID.randomUUID(), oracleRunId, oracleId, null, "failed", "MODEL_UNAVAILABLE",
				"c".repeat(64), "2025-02-02 00:00:00+00");

		final UUID fallbackRun = UUID.randomUUID();
		final Long cardId = insertCard();
		insertRun(fallbackRun, vocabularyVersion, "fixture", "model-c", "2025-03-01 00:00:00+00");
		insertItem(UUID.randomUUID(), fallbackRun, null, cardId, "abstained", null,
				"d".repeat(64), "2025-03-02 00:00:00+00");

		final var results = this.history.latestSuccessful(List.of(
				new TaggingIdentity(oracleId, null), new TaggingIdentity(null, cardId)));

		assertThat(results).containsOnlyKeys(new TaggingIdentity(oracleId, null),
				new TaggingIdentity(null, cardId));
		assertThat(results.get(new TaggingIdentity(oracleId, null)))
				.satisfies(result -> {
					assertThat(result.outcome()).isEqualTo("failed");
					assertThat(result.contentFingerprint()).isEqualTo("c".repeat(64));
					assertThat(result.provider()).isEqualTo("fixture");
					assertThat(result.model()).isEqualTo("model-b");
					assertThat(result.playbookVersion()).isEqualTo("0.2");
					assertThat(result.vocabularyFingerprint()).isEqualTo("a".repeat(64));
				});
		assertThat(results.get(new TaggingIdentity(null, cardId)).outcome()).isEqualTo("abstained");
		assertThat(this.history.latestSuccessful(List.of(new TaggingIdentity(UUID.randomUUID(), null))))
				.isEmpty();
		assertThat(this.history.latestSuccessful(List.of(new TaggingIdentity(null, -1L)))).isEmpty();
		assertThat(this.history.latestSuccessful(List.of())).isEmpty();
	}

	private void insertRun(UUID id, Long vocabularyVersion, String provider, String model, String startedAt) {
		this.jdbc.update("""
				INSERT INTO tagging_runs(id, mode, status, provider, model, playbook_version,
				                         vocabulary_version, vocabulary_fingerprint, processed_count,
				                         skipped_count, proposed_count, abstained_count, failed_count,
				                         started_at, completed_at)
				VALUES (?, 'full', 'completed', ?, ?, '0.2', ?, ?, 1, 0, 0, 0, 0,
				        ?::timestamptz, ?::timestamptz)
				""", id, provider, model, vocabularyVersion, "a".repeat(64), startedAt, startedAt);
	}

	private void insertItem(UUID id, UUID runId, UUID oracleId, Long fallbackId, String outcome,
			String error, String fingerprint, String createdAt) {
		this.jdbc.update("""
				INSERT INTO tagging_run_items(id, run_id, oracle_id, fallback_card_id,
				                              content_fingerprint, outcome, error_code, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?::timestamptz)
				""", id, runId, oracleId, fallbackId, fingerprint, outcome, error, createdAt);
	}

	private Long insertCard() {
		return this.jdbc.queryForObject("""
				INSERT INTO cards(scryfall_id, card_name, cmc, type_line, card_type, rarity, card_text,
				                  image_url, is_obsolete, is_basic_land, foil, game_changer, language,
				                  collector_number)
				VALUES (?, 'History fallback', 1, 'Sorcery', 'Sorcery', 'rare', 'Text.',
				        'https://example.test/card.png', false, false, false, false, 'en', '1')
				RETURNING id
				""", Long.class, UUID.randomUUID());
	}
}
