package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardFaceEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardFaceId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface CardFaceRepository extends JpaRepository<CardFaceEntity, CardFaceId> {

	/**
	 * Loads every face of several cards in one query, ordered so the mapper can
	 * build the list without a second sort.
	 */
	List<CardFaceEntity> findByCardIdInOrderByCardIdAscFaceIndexAsc(Collection<Long> cardIds);
}
