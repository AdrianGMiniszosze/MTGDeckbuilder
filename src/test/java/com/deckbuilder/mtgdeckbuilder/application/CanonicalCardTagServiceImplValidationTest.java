package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.application.implement.CanonicalCardTagServiceImpl;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAssignmentRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagAuditRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagKeyRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagProposalRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CanonicalCardTagRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TagRecommendationRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CanonicalCardTagConflictException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCanonicalCardTagException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagAssignmentEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposalData;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CanonicalCardTagServiceImplValidationTest {

    @Mock
    private CanonicalCardTagRepository tagRepository;
    @Mock
    private CanonicalCardTagKeyRepository keyRepository;
    @Mock
    private CanonicalCardTagAssignmentRepository assignmentRepository;
    @Mock
    private CanonicalCardTagProposalRepository proposalRepository;
    @Mock
    private CanonicalCardTagAuditRepository auditRepository;
    @Mock
    private CardRepository cardRepository;
    @Mock
    private TagRecommendationRepository recommendationRepository;
    @Mock
    private CurrentActorProvider currentActorProvider;

    private CanonicalCardTagServiceImpl service;

    @BeforeEach
    void setUp() {
        when(this.currentActorProvider.requireActor()).thenReturn(new Actor(1L, "admin", true));
        this.service = new CanonicalCardTagServiceImpl(this.tagRepository, this.keyRepository,
                this.assignmentRepository, this.proposalRepository, this.auditRepository, this.cardRepository,
                this.recommendationRepository, this.currentActorProvider);
    }

    @Test
    void nonAdminCannotListOrCreateCanonicalTags() {
        when(this.currentActorProvider.requireActor()).thenReturn(new Actor(2L, "user", false));

        assertThrows(ForbiddenOperationException.class,
                () -> this.service.findTags(null, null, null, null, Pageable.unpaged()));
        assertThrows(ForbiddenOperationException.class,
                () -> this.service.createTag(tag("valid_key", List.of()), "admin"));
        org.mockito.Mockito.verifyNoInteractions(this.tagRepository);
    }

    @Test
    void rejectsMalformedKeysAndAliasLists() {
        assertThrows(InvalidCanonicalCardTagException.class, () -> this.service.createTag(null, "admin"));
        assertThrows(InvalidCanonicalCardTagException.class, () -> this.service.createTag(tag(null, List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(tag("invalid-key", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(tag("a".repeat(101), List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(tag("valid_key", List.of("same", "same")), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(tag("valid_key", List.of("valid_key")), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(tag("valid_key", new ArrayList<>(java.util.Collections.nCopies(51, "alias"))),
                        "admin"));
    }

    @Test
    void rejectsMissingOrOversizedTagTextAndInvalidEnums() {
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", null, "Definition",
                        "effect", "public", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", " ", "Definition",
                        "effect", "public", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", "x".repeat(201), "Definition",
                        "effect", "public", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", "Label", "x".repeat(4001),
                        "effect", "public", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", "Label", "Definition",
                        "other", "public", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", "Label", "Definition",
                        null, "public", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", "Label", "Definition",
                        "effect", "private", List.of()), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createTag(new CanonicalCardTagData("valid", "Label", "Definition",
                        "effect", null, List.of()), "admin"));
    }

    @Test
    void validatesProposalAndAssignmentPayloads() {
        assertThrows(InvalidCanonicalCardTagException.class, () -> this.service.createProposal(null, "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createProposal(new CanonicalCardTagProposalData(null, "Label",
                        "Definition", "effect", "public"), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createProposal(new CanonicalCardTagProposalData("valid", " ",
                        "Definition", "effect", "public"), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createProposal(new CanonicalCardTagProposalData("valid", null,
                        "Definition", "effect", "public"), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createProposal(new CanonicalCardTagProposalData("valid", "x".repeat(201),
                        "Definition", "effect", "public"), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createProposal(new CanonicalCardTagProposalData("valid", "Label",
                        "Definition", "unknown", "public"), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.createProposal(new CanonicalCardTagProposalData("valid", "Label",
                        "Definition", "effect", "unknown"), "admin"));

        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.upsertAssignment(1L, null, null, "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.upsertAssignment(1L, null,
                        new CanonicalCardTagAssignmentData("intense", "high", null), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.upsertAssignment(1L, null,
                        new CanonicalCardTagAssignmentData("strong", "certain", null), "admin"));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.upsertAssignment(1L, null,
                        new CanonicalCardTagAssignmentData("strong", "high", "x".repeat(4001)), "admin"));
    }

    @Test
    void validatesFiltersAndEscapesLiteralSearchCharacters() {
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.findTags(null, "unknown", null, null, Pageable.unpaged()));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.findTags(null, null, "unknown", null, Pageable.unpaged()));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.findTags(null, null, null, "unknown", Pageable.unpaged()));
        assertThrows(InvalidCanonicalCardTagException.class,
                () -> this.service.findProposals("unknown", Pageable.unpaged()));

        when(this.tagRepository.search(anyString(), eq(null), eq(null), eq("active"), any(Pageable.class)))
                .thenReturn(Page.empty());
        this.service.findTags("a!%_", null, null, null, Pageable.unpaged());
        verify(this.tagRepository).search(eq("%a!!!%!_%"), eq(null), eq(null), eq("active"), any(Pageable.class));
        this.service.findTags(" ", " ", " ", " ", Pageable.unpaged());
        verify(this.tagRepository).search(eq(""), eq(null), eq(null), eq("active"), any(Pageable.class));
        when(this.proposalRepository.findAllByStatusOrderByCreatedAtAscIdAsc(eq("pending"), any(Pageable.class)))
                .thenReturn(Page.empty());
        this.service.findProposals(" ", Pageable.unpaged());
    }

    @Test
    void findAssignmentsToleratesMissingTagReference() {
        final CardEntity card = mock(CardEntity.class);
        final CanonicalCardTagAssignmentEntity assignment = new CanonicalCardTagAssignmentEntity();
        assignment.setId(UUID.randomUUID());
        assignment.setTagId(UUID.randomUUID());
        assignment.setVocabularyVersion(1L);
        when(this.cardRepository.findById(1L)).thenReturn(Optional.of(card));
        when(this.assignmentRepository.findAllByFallbackCardIdOrderByTagId(1L)).thenReturn(List.of(assignment));
        when(this.tagRepository.findAllById(any())).thenReturn(List.of());

        final var result = this.service.findAssignments(1L);

        assertEquals(1, result.assignments().size());
        assertEquals("", result.assignments().get(0).tagKey());
    }

    @Test
    void rejectsMergeIntoMergedTag() {
        final CanonicalCardTagEntity source = new CanonicalCardTagEntity();
        source.setId(UUID.randomUUID());
        source.setStatus("active");
        final CanonicalCardTagEntity target = new CanonicalCardTagEntity();
        target.setId(UUID.randomUUID());
        target.setStatus("merged");
        when(this.tagRepository.findById(source.getId())).thenReturn(Optional.of(source));
        when(this.tagRepository.findById(target.getId())).thenReturn(Optional.of(target));

        assertThrows(CanonicalCardTagConflictException.class,
                () -> this.service.mergeTag(source.getId(), target.getId(), "admin"));
        org.mockito.Mockito.verifyNoInteractions(this.recommendationRepository);
    }

    @Test
    void mergeSupersedesPendingRecommendationsForSourceTagInSameTransaction() {
        final CanonicalCardTagEntity source = activeTag("source_key");
        final CanonicalCardTagEntity target = activeTag("target_key");
        when(this.tagRepository.findById(source.getId())).thenReturn(Optional.of(source));
        when(this.tagRepository.findById(target.getId())).thenReturn(Optional.of(target));
        when(this.assignmentRepository.findAllByTagId(source.getId())).thenReturn(List.of());
        when(this.keyRepository.findAllByTagId(source.getId())).thenReturn(List.of());
        when(this.keyRepository.findAllByTagId(target.getId())).thenReturn(List.of());

        final var merged = this.service.mergeTag(source.getId(), target.getId(), "admin");

        assertEquals(target.getId(), merged.id());
        assertEquals("merged", source.getStatus());
        assertEquals(target.getId(), source.getMergedIntoId());
        org.mockito.Mockito.verify(this.recommendationRepository)
                .supersedePendingByTagId(source.getId());
        verify(this.recommendationRepository, org.mockito.Mockito.never())
                .supersedePendingByTagId(target.getId());
    }

    private static CanonicalCardTagEntity activeTag(String key) {
        final CanonicalCardTagEntity entity = new CanonicalCardTagEntity();
        entity.setId(UUID.randomUUID());
        entity.setTagKey(key);
        entity.setLabel(key);
        entity.setDefinition("Definition.");
        entity.setFamily("effect");
        entity.setVisibility("public");
        entity.setStatus("active");
        entity.setVersion(1L);
        entity.setCreatedBy("admin");
        entity.setUpdatedBy("admin");
        return entity;
    }

    private static CanonicalCardTagData tag(String key, List<String> aliases) {
        return new CanonicalCardTagData(key, "Label", "Definition", "effect", "public", aliases);
    }
}
