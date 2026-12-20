package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTag;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignment;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAssignmentSet;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagAuditEvent;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagData;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposal;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTagProposalData;
import com.deckbuilder.mtgdeckbuilder.model.PublicCanonicalCardTag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface CanonicalCardTagService {
	Page<CanonicalCardTag> findTags(String query, String family, String visibility, String status, Pageable pageable);

	CanonicalCardTag findTag(UUID id);

	CanonicalCardTag createTag(CanonicalCardTagData data, String actor);

	CanonicalCardTag updateTag(UUID id, CanonicalCardTagData data, String actor);

	CanonicalCardTag addAlias(UUID id, String alias, String actor);

	void removeAlias(UUID id, String alias, String actor);

	CanonicalCardTag mergeTag(UUID sourceId, UUID targetId, String actor);

	Page<CanonicalCardTagProposal> findProposals(String status, Pageable pageable);

	CanonicalCardTagProposal createProposal(CanonicalCardTagProposalData data, String actor);

	CanonicalCardTag approveProposal(UUID proposalId, String actor);

	CanonicalCardTagProposal rejectProposal(UUID proposalId, String note, String actor);

	CanonicalCardTagProposal mergeProposal(UUID proposalId, UUID targetId, String actor);

	CanonicalCardTagAssignmentSet findAssignments(Long cardId);

	CanonicalCardTagAssignment upsertAssignment(Long cardId, UUID tagId,
			CanonicalCardTagAssignmentData data, String actor);

	void deleteAssignment(Long cardId, UUID tagId, String actor);

	Page<CanonicalCardTagAuditEvent> findAudit(UUID targetId, Pageable pageable);

	List<PublicCanonicalCardTag> findPublicTags(Long cardId);
}
