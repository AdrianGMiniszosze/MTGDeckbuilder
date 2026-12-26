package com.deckbuilder.mtgdeckbuilder.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.persistence.EntityManager;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Transactional
@AutoConfigureMockMvc
class TaggingReviewHttpIntegrationTest extends PostgresIntegrationTest {
	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private EntityManager entityManager;
	@Autowired
	private UserRepository userRepository;

	private UUID oracleId;
	private UUID tagId;
	private UUID runId;
	private UUID recommendationId;
	private UUID cardScryfallId;
	private Long cardId;

	@BeforeEach
	void setUp() {
		final UserEntity admin = new UserEntity();
		admin.setName("Test Admin");
		admin.setUsername("admin");
		admin.setEmail("review-admin@example.test");
		admin.setHashedPassword("not-used");
		admin.setRole("ADMIN");
		this.userRepository.save(admin);

		this.oracleId = UUID.randomUUID();
		this.tagId = UUID.randomUUID();
		this.runId = UUID.randomUUID();
		this.recommendationId = UUID.randomUUID();
		this.cardScryfallId = UUID.randomUUID();
		this.cardId = this.jdbc.queryForObject("""
				INSERT INTO cards(scryfall_id, oracle_id, card_name, cmc, type_line, card_type, rarity,
				                  card_text, image_url, is_obsolete, is_basic_land, foil, game_changer,
				                  language, collector_number)
				VALUES (?, ?, 'Fixture Treasure', 1, 'Sorcery', 'Sorcery', 'rare',
				        'Create a Treasure token.', 'https://example.test/card.png', false, false, false,
				        false, 'en', '1')
				RETURNING id
				""", Long.class, this.cardScryfallId, this.oracleId);
		final Long vocabularyVersion = this.jdbc.queryForObject("""
				INSERT INTO tagging_vocabulary_snapshots(fingerprint, snapshot, created_at)
				VALUES (?, '[]'::jsonb, now()) RETURNING version
				""", Long.class, "a".repeat(64));
		this.jdbc.update("""
				INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility, status,
				                                version, created_by, updated_by, created_at, updated_at)
				VALUES (?, 'create-treasure', 'Create Treasure', 'Creates Treasure tokens.',
				        'effect', 'public', 'active', 1, 'fixture', 'fixture', now(), now())
				""", this.tagId);
		this.jdbc.update("""
				INSERT INTO canonical_card_tag_keys(alias_key, tag_id, key_type, created_by, created_at)
				VALUES ('create-treasure', ?, 'primary', 'fixture', now())
				""", this.tagId);
		this.jdbc.update("""
				INSERT INTO tagging_runs(id, mode, status, provider, model, playbook_version,
				                         vocabulary_version, vocabulary_fingerprint, processed_count,
				                         skipped_count, proposed_count, abstained_count, failed_count,
				                         started_at, completed_at)
				VALUES (?, 'full', 'completed', 'fixture', 'fixture-model', '0.2', ?, ?, 1, 0, 1, 0, 0, now(), now())
				""", this.runId, vocabularyVersion, "a".repeat(64));
		this.jdbc.update("""
				INSERT INTO tag_recommendations(id, run_id, oracle_id, tag_id, intensity, confidence,
				                                evidence, status, created_at)
				VALUES (?, ?, ?, ?, 'medium', 'high', 'Fixture Treasure: Create a Treasure token.', 'pending', now())
				""", this.recommendationId, this.runId, this.oracleId, this.tagId);
		this.jdbc.update("""
				INSERT INTO tagging_run_items(id, run_id, oracle_id, content_fingerprint, outcome, error_code, created_at)
				VALUES (?, ?, ?, ?, 'failed', 'MODEL_UNAVAILABLE', now())
				""", UUID.randomUUID(), this.runId, this.oracleId, "b".repeat(64));
		this.jdbc.update("""
				INSERT INTO tagging_vocabulary_gaps(id, run_id, oracle_id, suggested_key, explanation, created_at)
				VALUES (?, ?, ?, 'extra-turns', 'A useful concept is missing.', now())
				""", UUID.randomUUID(), this.runId, this.oracleId);
	}

	@Test
	void reviewEndpointsRequireAdministrator() throws Exception {
		this.mockMvc.perform(get("/admin/card-tags/recommendations"))
				.andExpect(status().isUnauthorized());
		this.mockMvc.perform(get("/admin/card-tags/recommendations")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
				.andExpect(status().isForbidden());
		this.mockMvc.perform(get("/admin/card-tags/recommendations")
						.with(admin()))
				.andExpect(status().isOk());
	}

	@Test
	void adminCanReviewAndReadRunFailuresAndGapsWithoutCreatingTagsFromGaps() throws Exception {
		this.mockMvc.perform(get("/admin/card-tags/recommendations")
						.param("status", "pending").param("pagesize", "10").with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].evidence").value("Fixture Treasure: Create a Treasure token."));
		this.mockMvc.perform(get("/admin/card-tags/recommendations/{id}", this.recommendationId).with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.assignment_conflict").value(false));
		this.mockMvc.perform(get("/admin/card-tags/runs").param("status", "completed").with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].id").value(this.runId.toString()));
		this.mockMvc.perform(get("/admin/card-tags/runs/{id}", this.runId).with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.model").value("fixture-model"));
		this.mockMvc.perform(get("/admin/card-tags/runs/{id}/items", this.runId)
						.param("outcome", "failed").with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items[0].error_code").value("MODEL_UNAVAILABLE"));
		final int tagsBefore = this.jdbc.queryForObject("SELECT count(*) FROM canonical_card_tags", Integer.class);
		this.mockMvc.perform(get("/admin/card-tags/vocabulary-gaps")
						.param("run_id", this.runId.toString()).with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].suggested_key").value("extra-turns"));
		assertThat(this.jdbc.queryForObject("SELECT count(*) FROM canonical_card_tags", Integer.class))
				.isEqualTo(tagsBefore);
		this.mockMvc.perform(post("/admin/card-tags/recommendations/{id}/reject", this.recommendationId)
						.with(admin()).contentType(MediaType.APPLICATION_JSON)
						.content("{\"review_note\":\"Needs more evidence\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("rejected"))
				.andExpect(jsonPath("$.reviewed_by").value("admin"));
		this.entityManager.flush();
		assertThat(this.jdbc.queryForObject(
				"SELECT count(*) FROM canonical_card_tag_assignments WHERE tag_id = ?", Integer.class, this.tagId))
				.isZero();
		assertThat(this.jdbc.queryForObject("""
				SELECT count(*) FROM canonical_card_tag_audit
				WHERE target_type = 'recommendation' AND target_id = ?
				""", Integer.class, this.recommendationId)).isEqualTo(1);
	}

	@Test
	void approvalPromotesOnceAndPublicReadExposesOnlyCanonicalAssignment() throws Exception {
		this.mockMvc.perform(get("/cards/{id}/tags", this.cardId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(0)));
		this.mockMvc.perform(post("/admin/card-tags/recommendations/{id}/approve", this.recommendationId)
						.with(admin()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("approved"))
				.andExpect(jsonPath("$.assignment_conflict").value(false));
		this.mockMvc.perform(get("/cards/{id}/tags", this.cardId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].tag_id").value(this.tagId.toString()))
				.andExpect(jsonPath("$[0].evidence").doesNotExist())
				.andExpect(jsonPath("$[0].confidence").doesNotExist())
				.andExpect(jsonPath("$[0].source").doesNotExist());
		assertThat(this.jdbc.queryForObject("""
				SELECT source FROM canonical_card_tag_assignments WHERE tag_id = ? AND oracle_id = ?
				""", String.class, this.tagId, this.oracleId)).isEqualTo("ai_text");
	}

	@Test
	void manualAssignmentConflictIsAtomicAndLeavesRecommendationPending() throws Exception {
		this.jdbc.update("""
				INSERT INTO canonical_card_tag_assignments(id, tag_id, oracle_id, intensity, confidence, source,
				                                            vocabulary_version, is_locked, created_by, updated_by,
				                                            created_at, updated_at)
				VALUES (?, ?, ?, 'strong', 'high', 'manual', 1, false, 'admin', 'admin', now(), now())
				""", UUID.randomUUID(), this.tagId, this.oracleId);
		this.mockMvc.perform(post("/admin/card-tags/recommendations/{id}/approve", this.recommendationId)
						.with(admin()))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error").value("TAGGING_REVIEW_CONFLICT"));
		assertThat(this.jdbc.queryForObject(
				"SELECT status FROM tag_recommendations WHERE id = ?", String.class, this.recommendationId))
				.isEqualTo("pending");
		assertThat(this.jdbc.queryForObject("""
				SELECT count(*) FROM canonical_card_tag_audit
				WHERE target_type = 'recommendation' AND target_id = ?
				""", Integer.class, this.recommendationId)).isZero();
	}

	@Test
	void reportsInvalidReviewIdentifiersOversizedNotesAndMissingResources() throws Exception {
		this.mockMvc.perform(get("/admin/card-tags/recommendations/not-a-uuid").with(admin()))
				.andExpect(status().isBadRequest());
		this.mockMvc.perform(get("/admin/card-tags/recommendations/{id}", UUID.randomUUID()).with(admin()))
				.andExpect(status().isNotFound());
		this.mockMvc.perform(get("/admin/card-tags/runs/{id}", UUID.randomUUID()).with(admin()))
				.andExpect(status().isNotFound());
		this.mockMvc.perform(post("/admin/card-tags/recommendations/{id}/reject", this.recommendationId)
						.with(admin()).contentType(MediaType.APPLICATION_JSON)
						.content("{\"review_note\":\"%s\"}".formatted("x".repeat(501))))
				.andExpect(status().isBadRequest());
	}

	private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
		return jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")).jwt(token -> token.subject("admin"));
	}
}
