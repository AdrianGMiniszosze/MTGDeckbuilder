package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.TaggingVocabularySnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TaggingVocabularySnapshotRepository
		extends JpaRepository<TaggingVocabularySnapshotEntity, Long> {
	Optional<TaggingVocabularySnapshotEntity> findByFingerprint(String fingerprint);
}
