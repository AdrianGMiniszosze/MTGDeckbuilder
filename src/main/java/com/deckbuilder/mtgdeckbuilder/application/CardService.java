package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.Card;
import com.deckbuilder.mtgdeckbuilder.model.CardLegality;
import com.deckbuilder.mtgdeckbuilder.model.CardPrintingsResult;
import com.deckbuilder.mtgdeckbuilder.model.CardRuling;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;

import java.util.List;
import java.util.Optional;

public interface CardService {
	CardSearchResult getAllCardsPage(int pageSize, int pageNumber, boolean includeObsolete);
	Optional<Card> getCardById(Long id);

	CardSearchResult searchCardsWithCriteria(CardSearchCriteria criteria, int pageSize, int pageNumber);

	List<Card> getRandomCards(int count, String type, String rarity, Long formatId);

	List<CardLegality> getCardLegalities(Long cardId);
	List<CardRuling> getCardRulings(Long cardId);
	CardPrintingsResult getCardPrintings(Long cardId, int pageSize, int pageNumber, String query);
}
