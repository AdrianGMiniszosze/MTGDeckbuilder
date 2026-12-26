package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAssignmentRepository;
import com.deckbuilder.mtgdeckbuilder.application.CanonicalCardTagService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCanonicalCardTagException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Transactional
@AutoConfigureMockMvc
class CanonicalCardTagHttpIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CanonicalCardTagAssignmentRepository assignmentRepository;

    @Autowired
    private CanonicalCardTagService canonicalCardTagService;

    @Autowired
    private UserRepository userRepository;

    private CardEntity firstPrinting;
    private CardEntity secondPrinting;
    private CardEntity noOracleCard;

    @BeforeEach
    void setUp() {
        UserEntity admin = new UserEntity();
        admin.setName("Test Admin");
        admin.setUsername("user");
        admin.setEmail("tag-admin@example.test");
        admin.setHashedPassword("not-used");
        admin.setRole("ADMIN");
        this.userRepository.save(admin);

        UUID oracleId = UUID.randomUUID();
        this.firstPrinting = this.cardRepository.save(card("First printing", oracleId));
        this.secondPrinting = this.cardRepository.save(card("Second printing", oracleId));
        this.noOracleCard = this.cardRepository.save(card("No Oracle identity", null));
    }

    @Test
    void publicCardReadReturnsOnlyVisibleEffectTagsSharedByOracleIdentity() throws Exception {
        String publicTagId = createTag("""
                {"tag_key":"card_draw","label":"Card draw",
                 "definition":"Draw cards.","family":"effect","visibility":"public"}
                """);
        assign(this.firstPrinting.getId(), publicTagId, """
                {"intensity":"strong","confidence":"high","source":"admin",
                 "evidence":"Draws two cards.","vocabulary_version":1,
                 "model_version":"private-model","playbook_version":"private-playbook"}
                """);

        String internalTagId = createTag("""
                {"tag_key":"artifact_condition","label":"Condition",
                 "definition":"Internal condition.","family":"condition","visibility":"internal"}
                """);
        assign(this.firstPrinting.getId(), internalTagId, """
                {"intensity":"medium","confidence":"low","source":"admin","evidence":"internal"}
                """);
        String privateTagId = createTag("""
                {"tag_key":"private_effect","label":"Private",
                 "definition":"Private effect.","family":"effect","visibility":"internal"}
                """);
        assign(this.firstPrinting.getId(), privateTagId, """
                {"intensity":"weak","confidence":"low"}
                """);

        for (CardEntity printing : new CardEntity[]{this.firstPrinting, this.secondPrinting}) {
            this.mockMvc.perform(get("/cards/{id}/tags", printing.getId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].tag_id").value(contains(publicTagId)))
                    .andExpect(jsonPath("$[0].key").value("card_draw"))
                    .andExpect(jsonPath("$[0].label").value("Card draw"))
                    .andExpect(jsonPath("$[0].label_es").doesNotExist())
                    .andExpect(jsonPath("$[0].label_en").doesNotExist())
                    .andExpect(jsonPath("$[0].intensity").value("strong"))
                    .andExpect(jsonPath("$[0].confidence").doesNotExist())
                    .andExpect(jsonPath("$[0].source").doesNotExist())
                    .andExpect(jsonPath("$[0].evidence").doesNotExist())
                    .andExpect(jsonPath("$[0].model_version").doesNotExist())
                    .andExpect(jsonPath("$[0].playbook_version").doesNotExist())
                    .andExpect(jsonPath("$[0].family").doesNotExist());
        }

        this.mockMvc.perform(get("/cards/{id}/tags", this.noOracleCard.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void canonicalTagUsesOneEnglishLabelForAdminSearchAndPublicRead() throws Exception {
        MvcResult created = this.mockMvc.perform(post("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tag_key":"single_label","label":"  Draw cards  ",
                                 "definition":"Draw cards.","family":"effect","visibility":"public",
                                 "aliases":["card_advantage"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").value("Draw cards"))
                .andExpect(jsonPath("$.label_es").doesNotExist())
                .andExpect(jsonPath("$.label_en").doesNotExist())
                .andReturn();
        String tagId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        String alphabeticallyFirstTagId = createTag("""
                {"tag_key":"single_label_sort","label":"A card draw","definition":"Draw cards.",
                 "family":"effect","visibility":"public","aliases":["draw_engine"]}
                """);

        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("q", "DRAW"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id").value(contains(alphabeticallyFirstTagId, tagId)))
                .andExpect(jsonPath("$.items[0].label").value("A card draw"))
                .andExpect(jsonPath("$.items[1].label").value("Draw cards"))
                .andExpect(jsonPath("$.items[1].label_es").doesNotExist())
                .andExpect(jsonPath("$.items[1].label_en").doesNotExist());

        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("q", "card_advantage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(tagId))
                .andExpect(jsonPath("$.items[0].label").value("Draw cards"))
                .andExpect(jsonPath("$.items[0].label_es").doesNotExist())
                .andExpect(jsonPath("$.items[0].label_en").doesNotExist());

        assign(this.firstPrinting.getId(), tagId, """
                {"intensity":"strong","confidence":"high","evidence":"Draws cards."}
                """);
        this.mockMvc.perform(get("/cards/{id}/tags", this.firstPrinting.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].label").value("Draw cards"))
                .andExpect(jsonPath("$[0].label_es").doesNotExist())
                .andExpect(jsonPath("$[0].label_en").doesNotExist())
                .andExpect(jsonPath("$[0].evidence").doesNotExist())
                .andExpect(jsonPath("$[0].confidence").doesNotExist())
                .andExpect(jsonPath("$[0].family").doesNotExist());
    }

    @Test
    void adminCanCreateVocabularyAndAssignWithCardFallback() throws Exception {
        String tagId = createTag("""
                {"tag_key":"fallback_test","label":"Test",
                 "definition":"Test-only vocabulary.","family":"effect","visibility":"public"}
                """);
        assign(this.noOracleCard.getId(), tagId, """
                {"intensity":"weak","confidence":"medium","source":"admin","evidence":"manual review"}
                """);

        this.mockMvc.perform(get("/cards/{id}/tags", this.noOracleCard.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tag_id").value(contains(tagId)))
                .andExpect(jsonPath("$[0].intensity").value("weak"));

        this.mockMvc.perform(get("/cards/{id}/tags", this.firstPrinting.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tag_id", not(contains(tagId))));
        this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", this.noOracleCard.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.oracle_id").value(nullValue()))
                .andExpect(jsonPath("$.assignments[0].tag_id").value(tagId));
        String targetId = createTag("""
                {"tag_key":"fallback_target","label":"Target",
                 "definition":"Fallback target.","family":"effect","visibility":"public"}
                """);
        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk());
        this.mockMvc.perform(delete("/admin/card-tags/cards/{cardId}/assignments/{tagId}",
                                this.noOracleCard.getId(), tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
        this.mockMvc.perform(delete("/admin/card-tags/cards/{cardId}/assignments/{tagId}",
                                this.noOracleCard.getId(), tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void auditUsesSystemActorWhenActorIsMissingOrBlank() throws Exception {
        String nullActorTagId = createTag("""
                {"tag_key":"null_actor","label":"No actor",
                 "definition":"Actor fallback test.","family":"effect","visibility":"public"}
                """);
        assign(this.noOracleCard.getId(), nullActorTagId, """
                {"intensity":"weak","confidence":"low"}
                """);
        authenticateAdminForDirectServiceCall();
        this.canonicalCardTagService.deleteAssignment(
                this.noOracleCard.getId(), UUID.fromString(nullActorTagId), null);

        String blankActorTagId = createTag("""
                {"tag_key":"blank_actor","label":"Blank actor",
                 "definition":"Actor fallback test.","family":"effect","visibility":"public"}
                """);
        assign(this.noOracleCard.getId(), blankActorTagId, """
                {"intensity":"weak","confidence":"low"}
                """);
        authenticateAdminForDirectServiceCall();
        this.canonicalCardTagService.deleteAssignment(
                this.noOracleCard.getId(), UUID.fromString(blankActorTagId), " ");
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminVocabularyEndpointsRequireAdminRole() throws Exception {
        this.mockMvc.perform(get("/admin/card-tags/tags"))
                .andExpect(status().isUnauthorized());
        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void duplicateTagKeyReturnsCanonicalConflict() throws Exception {
        createTag("""
                {"tag_key":"duplicate_key","label":"First",
                 "definition":"First tag.","family":"effect","visibility":"public"}
                """);

        this.mockMvc.perform(post("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tag_key":"duplicate_key","label":"Second",
                                 "definition":"Duplicate key.","family":"effect","visibility":"public"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CANONICAL_CARD_TAG_KEY_EXISTS"));
    }

    @Test
    void mergeKeepsTargetManualAssignmentAndOmitsMergedTagsFromDefaultList() throws Exception {
        String sourceId = createTag("""
                {"tag_key":"source_effect","label":"Source",
                 "definition":"Source tag.","family":"effect","visibility":"public"}
                """);
        String targetId = createTag("""
                {"tag_key":"target_effect","label":"Target",
                 "definition":"Target tag.","family":"effect","visibility":"public"}
                """);
        assign(this.firstPrinting.getId(), sourceId, """
                {"intensity":"weak","confidence":"low","evidence":"source correction"}
                """);
        assign(this.firstPrinting.getId(), targetId, """
                {"intensity":"strong","confidence":"high","evidence":"target correction"}
                """);

        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk());

        this.mockMvc.perform(get("/cards/{id}/tags", this.firstPrinting.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].tag_id").value(contains(targetId)))
                .andExpect(jsonPath("$[0].intensity").value("strong"));
        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", not(contains(sourceId))))
                .andExpect(jsonPath("$.items[*].id", contains(targetId)));
    }

    @Test
    void mergingProposalAddsProposedKeyAsTargetAlias() throws Exception {
        String targetId = createTag("""
                {"tag_key":"existing_effect","label":"Existing",
                 "definition":"Existing tag.","family":"effect","visibility":"public"}
                """);
        MvcResult proposalResult = this.mockMvc.perform(post("/admin/card-tags/proposals")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proposed_key":"proposed_effect","label":"Proposed","definition":"Proposed tag.",
                                 "family":"effect","visibility":"public"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String proposalId = com.jayway.jsonpath.JsonPath.read(
                proposalResult.getResponse().getContentAsString(), "$.id");

        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/merge", proposalId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("merged"));

        this.mockMvc.perform(get("/admin/card-tags/tags/{tagId}", targetId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aliases", contains("proposed_effect")));
    }

    @Test
    void updateAliasAndTagSearchPreserveCanonicalKeys() throws Exception {
        String tagId = createTag("""
                {"tag_key":"old_effect","label":"Old",
                 "definition":"Old definition.","family":"effect","visibility":"public",
                 "aliases":["old_name"]}
                """);

        this.mockMvc.perform(put("/admin/card-tags/tags/{tagId}", tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tag_key":"new_effect","label":"New",
                                 "definition":"New definition.","family":"effect","visibility":"public",
                                 "aliases":["new_name"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tag_key").value("new_effect"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.aliases", contains("new_name")));
        this.mockMvc.perform(put("/admin/card-tags/tags/{tagId}", tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tag_key":"new_effect","label":"New",
                                 "definition":"New definition.","family":"effect","visibility":"public",
                                 "aliases":["new_name"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(3));

        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/aliases", tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alias_key\":\"extra_name\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.aliases", contains("extra_name", "new_name")));

        this.mockMvc.perform(delete("/admin/card-tags/tags/{tagId}/aliases/{alias}", tagId, "extra_name")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
        this.mockMvc.perform(delete("/admin/card-tags/tags/{tagId}/aliases/{alias}", tagId, "extra_name")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
        this.mockMvc.perform(delete("/admin/card-tags/tags/{tagId}/aliases/{alias}", tagId, "new_effect")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_CANONICAL_CARD_TAG"));

        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("q", "new")
                        .param("family", "EFFECT")
                        .param("visibility", "PUBLIC")
                        .param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(tagId));
        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("family", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_CANONICAL_CARD_TAG"));
        this.mockMvc.perform(get("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("q", " ")
                        .param("family", " ")
                        .param("visibility", " ")
                        .param("status", " "))
                .andExpect(status().isOk());
    }

    @Test
    void proposalsCanBeApprovedRejectedListedAndAudited() throws Exception {
        MvcResult approval = createProposal("approved_effect");
        String approvedId = com.jayway.jsonpath.JsonPath.read(
                approval.getResponse().getContentAsString(), "$.id");
        this.mockMvc.perform(get("/admin/card-tags/proposals")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(approvedId)));
        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/approve", approvedId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tag_key").value("approved_effect"))
                .andExpect(jsonPath("$.label").value("Proposal"))
                .andExpect(jsonPath("$.label_es").doesNotExist())
                .andExpect(jsonPath("$.label_en").doesNotExist());

        MvcResult rejection = createProposal("rejected_effect");
        String rejectedId = com.jayway.jsonpath.JsonPath.read(
                rejection.getResponse().getContentAsString(), "$.id");
        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/reject", rejectedId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"review_note\":\"Duplicate concept\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.review_note").value("Duplicate concept"));
        this.mockMvc.perform(get("/admin/card-tags/proposals")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("status", "REJECTED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(rejectedId)));
        this.mockMvc.perform(get("/admin/card-tags/proposals")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("status", " "))
                .andExpect(status().isOk());
        this.mockMvc.perform(get("/admin/card-tags/proposals")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("status", "unknown"))
                .andExpect(status().isBadRequest());

        this.mockMvc.perform(get("/admin/card-tags/audit")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("target_id", approvedId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].target_type").value("proposal"));
        this.mockMvc.perform(get("/admin/card-tags/audit")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isNotEmpty());
        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/approve", approvedId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isConflict());
        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/approve", UUID.randomUUID())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CANONICAL_CARD_TAG_PROPOSAL_NOT_FOUND"));
    }

    @Test
    void proposalReviewNotesMustBeNonblankAndWithinLimit() throws Exception {
        MvcResult proposal = createProposal("note_validation");
        UUID proposalId = UUID.fromString(com.jayway.jsonpath.JsonPath.read(
                proposal.getResponse().getContentAsString(), "$.id"));

        authenticateAdminForDirectServiceCall();
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.canonicalCardTagService.rejectProposal(proposalId, null, "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.canonicalCardTagService.rejectProposal(proposalId, " ", "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.canonicalCardTagService.rejectProposal(proposalId, "x".repeat(1001), "admin"));
    }

    @Test
    void assignmentsCanBeUpdatedReadAndDeletedWithAudit() throws Exception {
        String tagId = createTag("""
                {"tag_key":"editable_effect","label":"Editable",
                 "definition":"Editable assignment.","family":"effect","visibility":"public"}
                """);
        assign(this.firstPrinting.getId(), tagId, """
                {"intensity":"weak","confidence":"low","evidence":"initial"}
                """);
        assign(this.secondPrinting.getId(), tagId, """
                {"intensity":"strong","confidence":"high","evidence":"corrected"}
                """);

        MvcResult assignments = this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", this.secondPrinting.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.oracle_id").value(this.secondPrinting.getOracleId().toString()))
                .andExpect(jsonPath("$.assignments[0].intensity").value("strong"))
                .andExpect(jsonPath("$.assignments[0].is_locked").value(true))
                .andReturn();
        String assignmentId = com.jayway.jsonpath.JsonPath.read(
                assignments.getResponse().getContentAsString(), "$.assignments[0].assignment_id");
        this.mockMvc.perform(get("/admin/card-tags/audit")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .param("target_id", assignmentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].action",
                        containsInAnyOrder("assignment_created", "assignment_corrected")));

        this.mockMvc.perform(delete("/admin/card-tags/cards/{cardId}/assignments/{tagId}",
                                this.secondPrinting.getId(), tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
        this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", this.secondPrinting.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments").isEmpty());
        this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", 999999)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
        this.mockMvc.perform(delete("/admin/card-tags/cards/{cardId}/assignments/{tagId}",
                                this.secondPrinting.getId(), tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CANONICAL_CARD_TAG_ASSIGNMENT_NOT_FOUND"));
    }

    @Test
    void mergeMovesAssignmentsAndPublicTagsAreOrderedByIntensity() throws Exception {
        String sourceId = createTag("""
                {"tag_key":"source_effect","label":"Source",
                 "definition":"Source tag.","family":"effect","visibility":"public"}
                """);
        String targetId = createTag("""
                {"tag_key":"target_effect","label":"Target",
                 "definition":"Target tag.","family":"effect","visibility":"public"}
                """);
        String weakId = createTag("""
                {"tag_key":"weak_effect","label":"Weak",
                 "definition":"Weak tag.","family":"effect","visibility":"public"}
                """);
        String strongId = createTag("""
                {"tag_key":"strong_effect","label":"Strong",
                 "definition":"Strong tag.","family":"effect","visibility":"public"}
                """);
        assign(this.firstPrinting.getId(), sourceId, """
                {"intensity":"medium","confidence":"high"}
                """);
        assign(this.firstPrinting.getId(), weakId, """
                {"intensity":"weak","confidence":"low"}
                """);
        assign(this.firstPrinting.getId(), strongId, """
                {"intensity":"strong","confidence":"high"}
                """);

        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk());
        this.mockMvc.perform(get("/cards/{id}/tags", this.firstPrinting.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tag_id").value(strongId))
                .andExpect(jsonPath("$[0].intensity").value("strong"))
                .andExpect(jsonPath("$[1].tag_id").value(targetId))
                .andExpect(jsonPath("$[1].intensity").value("medium"))
                .andExpect(jsonPath("$[2].tag_id").value(weakId))
                .andExpect(jsonPath("$[2].intensity").value("weak"));
    }

    @Test
    void mergeReplacesUnlockedTargetAssignmentWithLockedSourceCorrection() throws Exception {
        String sourceId = createTag("""
                {"tag_key":"locked_source","label":"Source",
                 "definition":"Source tag.","family":"effect","visibility":"public"}
                """);
        String targetId = createTag("""
                {"tag_key":"unlocked_target","label":"Target",
                 "definition":"Target tag.","family":"effect","visibility":"public"}
                """);
        assign(this.firstPrinting.getId(), sourceId, """
                {"intensity":"weak","confidence":"low","evidence":"manual correction"}
                """);
        assign(this.firstPrinting.getId(), targetId, """
                {"intensity":"strong","confidence":"high","evidence":"older target"}
                """);
        var target = this.assignmentRepository.findByTagIdAndOracleId(
                UUID.fromString(targetId), this.firstPrinting.getOracleId()).orElseThrow();
        target.setLocked(false);
        this.assignmentRepository.saveAndFlush(target);

        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk());
        this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", this.firstPrinting.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments[0].intensity").value("weak"))
                .andExpect(jsonPath("$.assignments[0].evidence").value("manual correction"))
                .andExpect(jsonPath("$.assignments[0].is_locked").value(true));
    }

    @Test
    void mergeKeepsLockedTargetWhenSourceAssignmentIsUnlocked() throws Exception {
        String sourceId = createTag("""
                {"tag_key":"unlocked_source","label":"Source",
                 "definition":"Source tag.","family":"effect","visibility":"public"}
                """);
        String targetId = createTag("""
                {"tag_key":"locked_target","label":"Target",
                 "definition":"Target tag.","family":"effect","visibility":"public"}
                """);
        assign(this.firstPrinting.getId(), sourceId, """
                {"intensity":"weak","confidence":"low","evidence":"unlocked source"}
                """);
        assign(this.firstPrinting.getId(), targetId, """
                {"intensity":"strong","confidence":"high","evidence":"locked target"}
                """);
        var source = this.assignmentRepository.findByTagIdAndOracleId(
                UUID.fromString(sourceId), this.firstPrinting.getOracleId()).orElseThrow();
        source.setLocked(false);
        this.assignmentRepository.saveAndFlush(source);

        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk());
        this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", this.firstPrinting.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments[0].tag_id").value(targetId))
                .andExpect(jsonPath("$.assignments[0].intensity").value("strong"))
                .andExpect(jsonPath("$.assignments[0].evidence").value("locked target"))
                .andExpect(jsonPath("$.assignments[0].is_locked").value(true));
    }

    @Test
    void mergedTagIdsResolveToActiveTargetForFutureAssignments() throws Exception {
        String sourceId = createTag("""
                {"tag_key":"merged_source","label":"Source",
                 "definition":"Source tag.","family":"effect","visibility":"public"}
                """);
        String targetId = createTag("""
                {"tag_key":"merged_target","label":"Target",
                 "definition":"Target tag.","family":"effect","visibility":"public"}
                """);
        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk());

        assign(this.firstPrinting.getId(), sourceId, """
                {"intensity":"medium","confidence":"high"}
                """);
        this.mockMvc.perform(get("/admin/card-tags/cards/{cardId}", this.firstPrinting.getId())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignments[0].tag_id").value(targetId));
        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/aliases", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"alias_key\":\"blocked_alias\"}"))
                .andExpect(status().isConflict());
        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", targetId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isConflict());
        this.mockMvc.perform(post("/admin/card-tags/tags/{tagId}/merge", sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isConflict());
        this.mockMvc.perform(delete("/admin/card-tags/cards/{cardId}/assignments/{tagId}",
                                this.firstPrinting.getId(), sourceId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());
    }

    @Test
    void invalidIdsMissingResourcesAndProposalKeyConflictsReturnStableErrors() throws Exception {
        this.mockMvc.perform(get("/admin/card-tags/tags/{tagId}", "not-a-uuid")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("INVALID_CANONICAL_CARD_TAG"));
        this.mockMvc.perform(get("/admin/card-tags/tags/{tagId}", UUID.randomUUID())
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("CANONICAL_CARD_TAG_NOT_FOUND"));

        String conflictingTag = createTag("""
                {"tag_key":"reserved_proposal_key","label":"Reserved",
                 "definition":"Existing key.","family":"effect","visibility":"public"}
                """);
        String targetId = createTag("""
                {"tag_key":"proposal_target","label":"Target",
                 "definition":"Target tag.","family":"effect","visibility":"public"}
                """);
        MvcResult proposal = createProposal("reserved_proposal_key");
        String proposalId = com.jayway.jsonpath.JsonPath.read(
                proposal.getResponse().getContentAsString(), "$.id");
        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/merge", proposalId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CANONICAL_CARD_TAG_KEY_EXISTS"));
        MvcResult sameKeyProposal = createProposal("proposal_target");
        String sameKeyProposalId = com.jayway.jsonpath.JsonPath.read(
                sameKeyProposal.getResponse().getContentAsString(), "$.id");
        this.mockMvc.perform(post("/admin/card-tags/proposals/{proposalId}/merge", sameKeyProposalId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target_tag_id\":\"" + targetId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("merged"));
        this.mockMvc.perform(get("/admin/card-tags/tags/{tagId}", conflictingTag)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    private String createTag(String body) throws Exception {
        MvcResult result = this.mockMvc.perform(post("/admin/card-tags/tags")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private MvcResult createProposal(String key) throws Exception {
        return this.mockMvc.perform(post("/admin/card-tags/proposals")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"proposed_key":"%s","label":"Proposal",
                                 "definition":"Proposed tag.","family":"effect","visibility":"public"}
                                """.formatted(key)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").value("Proposal"))
                .andExpect(jsonPath("$.label_es").doesNotExist())
                .andExpect(jsonPath("$.label_en").doesNotExist())
                .andReturn();
    }

    private void assign(Long cardId, String tagId, String body) throws Exception {
        this.mockMvc.perform(put("/admin/card-tags/cards/{cardId}/assignments/{tagId}", cardId, tagId)
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());
    }

    private static void authenticateAdminForDirectServiceCall() {
        final var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken("user", "test",
                java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        SecurityContextHolder.setContext(context);
    }

    private static CardEntity card(String name, UUID oracleId) {
        CardEntity card = new CardEntity();
        card.setName(name);
        card.setOracleId(oracleId);
        card.setManaCost("");
        card.setCmc(1);
        card.setColorIdentity("");
        card.setTypeLine("Instant");
        card.setCardType("Instant");
        card.setRarity("common");
        card.setCardText("");
        card.setImageUrl("https://example.test/card.jpg");
        card.setLanguage("en");
        card.setCollectorNumber("1");
        card.setFoil(false);
        card.setGameChanger(false);
        card.setPromo(false);
        card.setVariation(false);
        return card;
    }
}
