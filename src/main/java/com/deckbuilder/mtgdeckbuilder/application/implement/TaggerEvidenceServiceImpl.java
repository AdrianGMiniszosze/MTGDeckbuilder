package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.TaggerEvidenceService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TaggerEvidenceRepository;
import com.deckbuilder.mtgdeckbuilder.model.TaggerEvidence;
import com.deckbuilder.mtgdeckbuilder.model.TaggerMapping;
import com.deckbuilder.mtgdeckbuilder.model.TaggerTag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TaggerEvidenceServiceImpl implements TaggerEvidenceService {

	private final TaggerEvidenceRepository repository;

	@Override
	@Transactional(readOnly = true)
	public Page<TaggerTag> findLatestTags(String query, Pageable pageable) {
		return this.repository.findLatestTags(query, pageable);
	}

	@Override
	@Transactional(readOnly = true)
	public Page<TaggerEvidence> findEvidence(UUID taggerTagId, UUID oracleId, Long version, Pageable pageable) {
		return this.repository.findEvidence(taggerTagId, oracleId, version, pageable);
	}

	@Override
	@Transactional(readOnly = true)
	public Page<TaggerMapping> findMappings(UUID taggerTagId, Pageable pageable) {
		return this.repository.findMappings(taggerTagId, pageable);
	}

	@Override
	@Transactional
	public TaggerMapping upsertMapping(UUID taggerTagId, UUID canonicalTagId, String actor) {
		return this.repository.upsertMapping(taggerTagId, canonicalTagId, actor);
	}

	@Override
	@Transactional
	public void revokeMapping(UUID taggerTagId, UUID canonicalTagId, String actor) {
		this.repository.revokeMapping(taggerTagId, canonicalTagId, actor);
	}
}
