package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CollectionEntryRepository
		extends JpaRepository<CollectionEntryEntity, Long>, CollectionEntryRepositoryCustom {

	Optional<CollectionEntryEntity> findByIdAndUserId(Long id, Long userId);
}
