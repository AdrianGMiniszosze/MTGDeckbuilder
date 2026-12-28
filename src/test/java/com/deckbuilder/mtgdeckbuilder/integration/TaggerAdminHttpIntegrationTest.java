package com.deckbuilder.mtgdeckbuilder.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Transactional
@AutoConfigureMockMvc
class TaggerAdminHttpIntegrationTest extends PostgresIntegrationTest {

	private static final UUID FIRST_TAG_ID = UUID.fromString("6b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID SECOND_TAG_ID = UUID.fromString("7b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID FIRST_ORACLE_ID = UUID.fromString("1b5b90c1-bc13-41be-a2e4-0dd80e278a00");
	private static final UUID SECOND_ORACLE_ID = UUID.fromString("2b5b90c1-bc13-41be-a2e4-0dd80e278a00");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	void setUp() {
		final UserEntity admin = new UserEntity();
		admin.setName("Test Admin");
		admin.setUsername("user");
		admin.setEmail("tagger-admin@example.test");
		admin.setHashedPassword("not-used");
		admin.setRole("ADMIN");
		this.userRepository.save(admin);

		final UUID runId = UUID.randomUUID();
		jdbcTemplate.update("""
				INSERT INTO tagger_import_runs(id, version, sha256, source_name, status, tags_count, evidence_count,
				                               unknown_oracle_count, error_count, started_at, completed_at)
				VALUES (?, 1, ?, 'fixture.json', 'complete', 2, 2, 0, 0, now(), now())
				""", runId, UUID.randomUUID().toString().replace("-", "").repeat(2));
		insertTag(runId, FIRST_TAG_ID, "card-draw", "Card Draw");
		insertTag(runId, SECOND_TAG_ID, "removal", "Removal");
		insertEvidence(runId, FIRST_TAG_ID, FIRST_ORACLE_ID, "very_strong", "Main effect");
		insertEvidence(runId, SECOND_TAG_ID, SECOND_ORACLE_ID, "median", null);
	}

	@Test
	void taggerEvidenceEndpointsRequireAdminRole() throws Exception {
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags"))
				.andExpect(status().isUnauthorized());
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
				.andExpect(status().isForbidden());
	}

	@Test
	void adminCanReadLatestTaggerTagsAndEvidenceByOracleId() throws Exception {
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(2)));

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags")
						.param("q", "card draw")
						.param("pagesize", "10")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].tagger_tag_id").value(FIRST_TAG_ID.toString()))
				.andExpect(jsonPath("$.items[0].slug").value("card-draw"))
				.andExpect(jsonPath("$.items[0].label").value("Card Draw"));

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/evidence", FIRST_TAG_ID)
					.param("oracle_id", FIRST_ORACLE_ID.toString())
					.param("version", "1")
					.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(1)))
				.andExpect(jsonPath("$.items[0].oracle_id").value(FIRST_ORACLE_ID.toString()))
				.andExpect(jsonPath("$.items[0].weight").value("very_strong"))
				.andExpect(jsonPath("$.items[0].annotation").value("Main effect"));

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/evidence", FIRST_TAG_ID)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(1)));

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/evidence", FIRST_TAG_ID)
						.param("version", "2")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("TAGGER_VERSION_NOT_FOUND"));

		this.jdbcTemplate.update("""
				INSERT INTO tagger_import_runs(id, version, sha256, source_name, status, tags_count, evidence_count,
				                               unknown_oracle_count, error_count, started_at, completed_at)
				VALUES (?, 2, ?, 'failed.json', 'failed', 0, 0, 0, 1, now(), now())
				""", UUID.randomUUID(), "f".repeat(64));
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/evidence", FIRST_TAG_ID)
						.param("version", "2")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("TAGGER_VERSION_NOT_FOUND"));

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/evidence", UUID.randomUUID())
						.param("version", "1")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("TAGGER_TAG_NOT_FOUND"));
	}

	@Test
	void latestTagListIsEmptyBeforeAnyCompletedSnapshot() throws Exception {
		this.jdbcTemplate.update("DELETE FROM tagger_import_runs");

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(0)))
				.andExpect(jsonPath("$.total_count").value(0));

		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/evidence", FIRST_TAG_ID)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error").value("TAGGER_VERSION_NOT_FOUND"));
	}

	@Test
	void adminCanCreateManyToManyMappingsAndRevokeWithoutDeletingHistory() throws Exception {
		final String firstCanonicalId = createCanonicalTag("card_draw_canonical");
		final String secondCanonicalId = createCanonicalTag("card_advantage");

		final String firstMappingId = putMapping(FIRST_TAG_ID, firstCanonicalId);
		this.mockMvc.perform(put(mappingPath(FIRST_TAG_ID, firstCanonicalId))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.mapping_id").value(firstMappingId));
		putMapping(FIRST_TAG_ID, secondCanonicalId);
		putMapping(SECOND_TAG_ID, firstCanonicalId);

        this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/mappings", FIRST_TAG_ID)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(2)))
				.andExpect(jsonPath("$.items[0].canonical_label").value("Tag"))
				.andExpect(jsonPath("$.items[0].canonical_label_en").doesNotExist());
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/mappings", SECOND_TAG_ID)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(1)));

		this.mockMvc.perform(delete(mappingPath(FIRST_TAG_ID, firstCanonicalId))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNoContent());
		this.mockMvc.perform(delete(mappingPath(FIRST_TAG_ID, firstCanonicalId))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNoContent());
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/mappings", FIRST_TAG_ID)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items", hasSize(2)))
				.andExpect(jsonPath("$.items[?(@.revoked_at != null)]", hasSize(1)));
		this.mockMvc.perform(delete(mappingPath(FIRST_TAG_ID, UUID.randomUUID().toString()))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound());
		assertThat(this.jdbcTemplate.queryForObject(
				"SELECT count(*) FROM canonical_card_tag_assignments", Integer.class)).isZero();
	}

	@Test
	void adminCannotMapUnknownOrMergedTags() throws Exception {
		final String canonicalId = createCanonicalTag("canonical_before_merge");
		final String mergedId = createCanonicalTag("canonical_merged");
		this.mockMvc.perform(post("/admin/card-tags/tags/{tag_id}/merge", canonicalId)
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"target_tag_id\":\"" + mergedId + "\"}"))
				.andExpect(status().isOk());

		this.mockMvc.perform(put(mappingPath(FIRST_TAG_ID, canonicalId))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isConflict());
		this.mockMvc.perform(put(mappingPath(UUID.randomUUID(), mergedId))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound());
		this.mockMvc.perform(put(mappingPath(FIRST_TAG_ID, UUID.randomUUID().toString()))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound());
	}

	@Test
	void mappingEndpointsRejectMalformedIdentifiersAndUnknownTags() throws Exception {
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/not-a-uuid/mappings")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isBadRequest());
		this.mockMvc.perform(get("/admin/card-tags/tagger-tags/{tagger_tag_id}/mappings", UUID.randomUUID())
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isNotFound());
	}

	private String createCanonicalTag(String key) throws Exception {
		final var result = this.mockMvc.perform(post("/admin/card-tags/tags")
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"tag_key":"%s","label":"Tag",
								 "definition":"Reviewed canonical tag.","family":"effect","visibility":"internal"}
								""".formatted(key)))
				.andExpect(status().isCreated())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private String putMapping(UUID externalTagId, String canonicalTagId) throws Exception {
		final var result = this.mockMvc.perform(put(mappingPath(externalTagId, canonicalTagId))
						.with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
				.andExpect(status().isOk())
				.andReturn();
		return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.mapping_id");
	}

	private static String mappingPath(UUID taggerTagId, String canonicalTagId) {
		return "/admin/card-tags/tagger-tags/%s/mappings/%s".formatted(taggerTagId, canonicalTagId);
	}

	private void insertTag(UUID runId, UUID tagId, String slug, String label) {
		this.jdbcTemplate.update("""
				INSERT INTO tagger_import_tags(id, run_id, tagger_tag_id, slug, label, uri, tag_type, description,
				                               parent_ids, child_ids, aliases)
				VALUES (?, ?, ?, ?, ?, ?, 'oracle', ?, '[]'::jsonb, '[]'::jsonb, '[]'::jsonb)
				""", UUID.randomUUID(), runId, tagId, slug, label, "https://tagger.scryfall.com/tags/" + tagId,
				"Fixture evidence");
	}

	private void insertEvidence(UUID runId, UUID tagId, UUID oracleId, String weight, String annotation) {
		this.jdbcTemplate.update("""
				INSERT INTO tagger_import_evidence(id, run_id, tagger_tag_id, oracle_id, weight, annotation)
				VALUES (?, ?, ?, ?, ?, ?)
				""", UUID.randomUUID(), runId, tagId, oracleId, weight, annotation);
	}
}
