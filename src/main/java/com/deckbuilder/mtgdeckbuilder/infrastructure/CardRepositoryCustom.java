package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;

/**
 * Custom repository interface for complex card search operations using EntityManager
 */
public interface CardRepositoryCustom {

    /**
     * Advanced search with detailed criteria using EntityManager for dynamic query building
     */
    Page<CardEntity> searchCardsWithDetailedCriteria(CardSearchCriteria criteria, Pageable pageable);

    /**
     * Advanced search that returns one representative card per oracle identity.
     * Cards without an oracle id are returned individually.
     */
    Page<CardEntity> searchUniqueCardsWithDetailedCriteria(CardSearchCriteria criteria, Pageable pageable);

    /**
     * Random card selection with optional filters using EntityManager
     */
    List<CardEntity> findRandomCards(int count, String type, String rarity, Long formatId);

    /**
     * Every printing whose exact English name (or front face) matches one of
     * the normalized names. Obsolete printings are included on purpose.
     */
    List<CardPrintingCandidate> findPrintingsByNames(Collection<String> normalizedNames);

    /**
     * Printings in the given sets and collector numbers, used by the exact
     * {@code (SET) number} resolution path.
     */
    List<CardPrintingCandidate> findPrintingsBySetCodes(Collection<String> normalizedSetCodes,
            Collection<String> normalizedCollectorNumbers);
}
