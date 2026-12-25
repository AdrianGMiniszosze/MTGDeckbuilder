package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.tagging.TaggingCardSource;
import com.deckbuilder.mtgdeckbuilder.model.tagging.TaggingRunRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class TaggingCardSourceIntegrationTest extends PostgresIntegrationTest {
	@Autowired
	private TaggingCardSource source;
	@Autowired
	private JdbcTemplate jdbc;

	private UUID oracleId;
	private Long currentPrintingId;
	private Long fallbackCardId;

	@BeforeEach
	void setUp() {
		this.oracleId = UUID.randomUUID();
		card(UUID.randomUUID(), this.oracleId, "Old printing", "Old text.", false, "2020-01-01 00:00:00+00");
		this.currentPrintingId = card(UUID.randomUUID(), this.oracleId, "Current printing", "Card text.",
				false, "2024-01-01 00:00:00+00");
		this.fallbackCardId = card(UUID.randomUUID(), null, "Fallback card", "Fallback text.", false,
				"2024-01-01 00:00:00+00");
		this.jdbc.update("UPDATE cards SET layout = NULL WHERE id = ?", this.fallbackCardId);
		card(UUID.randomUUID(), UUID.randomUUID(), "Obsolete", "Hidden text.", true, "2025-01-01 00:00:00+00");
		this.jdbc.update("""
				INSERT INTO card_faces(card_id, face_index, name, mana_cost, type_line, oracle_text, face_data)
				VALUES (?, 1, 'Back', '', 'Creature', 'Back text.', '{}'::jsonb),
				       (?, 0, 'Front', '', 'Sorcery', 'Front text.', '{}'::jsonb)
				""", this.currentPrintingId, this.currentPrintingId);
		this.jdbc.update("INSERT INTO card_keywords(card_id, keyword) VALUES (?, 'Flying'), (?, 'Ward')",
				this.currentPrintingId, this.currentPrintingId);
	}

	@Test
	void selectsCurrentOraclePrintingLoadsSortedFacesAndKeywordsAndFingerprintsRelevantText() {
		final var cards = this.source.load(new TaggingRunRequest("pilot", true, 25, null), List.of());

		assertThat(cards).hasSize(2);
		assertThat(this.source.load(new TaggingRunRequest("full", true, null, null), List.of()))
				.hasSize(2);
		final var oracleCard = cards.get(0);
		assertThat(oracleCard.request().oracleId()).isEqualTo(this.oracleId);
		assertThat(oracleCard.request().cardId()).isNull();
		assertThat(oracleCard.request().faces()).extracting(face -> face.name())
				.containsExactly("Front", "Back");
		assertThat(oracleCard.request().faces()).extracting(face -> face.oracleText())
				.containsExactly("Front text.", "Back text.");
		assertThat(oracleCard.request().keywords()).containsExactly("Flying", "Ward");
		assertThat(oracleCard.contentFingerprint()).hasSize(64);

		final var fallback = cards.get(1);
		assertThat(fallback.request().oracleId()).isNull();
		assertThat(fallback.request().cardId()).isEqualTo(this.fallbackCardId);
		assertThat(fallback.request().faces()).singleElement().satisfies(face -> {
			assertThat(face.name()).isEqualTo("Fallback card");
			assertThat(face.oracleText()).isEqualTo("Fallback text.");
			assertThat(face.typeLine()).isEqualTo("Sorcery");
		});

		final String previousFingerprint = oracleCard.contentFingerprint();
		this.jdbc.update("UPDATE card_faces SET oracle_text = 'Changed text.' WHERE card_id = ? AND face_index = 0",
				this.currentPrintingId);
		assertThat(this.source.load(new TaggingRunRequest("pilot", true, 25, null), List.of())
				.getFirst().contentFingerprint()).isNotEqualTo(previousFingerprint);
	}

	@Test
	void limitAndRetryFilterSelectOnlyFailedOracleOrFallbackIdentities() {
		assertThat(this.source.load(new TaggingRunRequest("pilot", true, 1, null), List.of()))
				.hasSize(1);

		final UUID retryRunId = UUID.randomUUID();
		final Long vocabularyVersion = this.jdbc.queryForObject("""
				INSERT INTO tagging_vocabulary_snapshots(fingerprint, snapshot, created_at)
				VALUES (?, '[]'::jsonb, now()) RETURNING version
				""", Long.class, "a".repeat(64));
		this.jdbc.update("""
				INSERT INTO tagging_runs(id, mode, status, playbook_version, vocabulary_version,
				                         vocabulary_fingerprint, processed_count, skipped_count, proposed_count,
				                         abstained_count, failed_count, started_at, completed_at)
				VALUES (?, 'full', 'completed', '0.2', ?, ?, 2, 0, 0, 0, 2, now(), now())
				""", retryRunId, vocabularyVersion, "a".repeat(64));
		this.jdbc.update("""
				INSERT INTO tagging_run_items(id, run_id, oracle_id, fallback_card_id, content_fingerprint,
				                              outcome, error_code, created_at)
				VALUES (?, ?, ?, NULL, ?, 'failed', 'MODEL_UNAVAILABLE', now()),
				       (?, ?, NULL, ?, ?, 'failed', 'MODEL_UNAVAILABLE', now())
				""", UUID.randomUUID(), retryRunId, this.oracleId, "b".repeat(64),
				UUID.randomUUID(), retryRunId, this.fallbackCardId, "c".repeat(64));

		final var retry = this.source.load(
				new TaggingRunRequest("pilot", true, 25, retryRunId), List.of());

		assertThat(retry).hasSize(2);
		assertThat(retry).extracting(card -> card.request().oracleId())
				.containsExactly(this.oracleId, null);
	}

	private Long card(UUID scryfallId, UUID oracle, String name, String text, boolean obsolete, String importedAt) {
		return this.jdbc.queryForObject("""
				INSERT INTO cards(scryfall_id, oracle_id, card_name, cmc, type_line, card_type, rarity,
				                  card_text, image_url, is_obsolete, is_basic_land, foil, game_changer,
				                  language, collector_number, layout, imported_at)
				VALUES (?, ?, ?, 1, 'Sorcery', 'Sorcery', 'rare', ?, 'https://example.test/card.png',
				        ?, false, false, false, 'en', '1', 'normal', ?::timestamptz)
				RETURNING id
				""", Long.class, scryfallId, oracle, name, text, obsolete, importedAt);
	}
}
