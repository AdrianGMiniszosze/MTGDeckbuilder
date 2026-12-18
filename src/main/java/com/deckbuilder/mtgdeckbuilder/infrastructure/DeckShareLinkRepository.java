package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckShareLinkEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DeckShareLinkRepository extends JpaRepository<DeckShareLinkEntity, Long> {

	Optional<DeckShareLinkEntity> findByTokenHash(String tokenHash);

	List<DeckShareLinkEntity> findByDeckIdOrderByCreatedAtDescIdDesc(Long deckId);

	Optional<DeckShareLinkEntity> findByIdAndDeckId(Long id, Long deckId);
}
