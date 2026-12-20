package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CanonicalCardTagKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Collection;
import java.util.UUID;

@Repository
public interface CanonicalCardTagKeyRepository extends JpaRepository<CanonicalCardTagKeyEntity, String> {
	Optional<CanonicalCardTagKeyEntity> findByAliasKey(String aliasKey);

	List<CanonicalCardTagKeyEntity> findAllByTagIdOrderByKeyTypeAscAliasKeyAsc(UUID tagId);

	List<CanonicalCardTagKeyEntity> findAllByTagId(UUID tagId);

	List<CanonicalCardTagKeyEntity> findAllByTagIdIn(Collection<UUID> tagIds);

	List<CanonicalCardTagKeyEntity> findAllByTagIdInAndKeyType(Collection<UUID> tagIds, String keyType);
}
