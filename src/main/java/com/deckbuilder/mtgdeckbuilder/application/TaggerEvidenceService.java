package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.TaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.TaggerMapping;
import com.deckbuilder.mtgdeckbuilder.model.TaggerTag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface TaggerEvidenceService {
	Page<TaggerTag> findLatestTags(String query, Pageable pageable);

	Page<TaggerEvidence> findEvidence(UUID taggerTagId, UUID oracleId, Long version, Pageable pageable);

	Page<TaggerMapping> findMappings(UUID taggerTagId, Pageable pageable);

	TaggerMapping upsertMapping(UUID taggerTagId, UUID canonicalTagId, String actor);

	void revokeMapping(UUID taggerTagId, UUID canonicalTagId, String actor);
}
