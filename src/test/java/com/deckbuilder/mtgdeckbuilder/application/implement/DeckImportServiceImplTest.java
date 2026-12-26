package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckValidationService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidImportTextException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DeckImportServiceImplTest {

	@Test
	@DisplayName("Service enforces the text length limit for direct callers")
	void serviceRejectsOversizedText() {
		final DeckRepository decks = mock(DeckRepository.class);
		final CardRepository cards = mock(CardRepository.class);
		final CardInDeckRepository cardRows = mock(CardInDeckRepository.class);
		final DeckCommanderRepository commanders = mock(DeckCommanderRepository.class);
		final FormatRepository formats = mock(FormatRepository.class);
		final DeckService deckService = mock(DeckService.class);
		final DeckValidationService validation = mock(DeckValidationService.class);
		final CurrentActorProvider actors = mock(CurrentActorProvider.class);
		final DeckEntityMapper mapper = mock(DeckEntityMapper.class);
		final DeckEntity entity = new DeckEntity();
		entity.setId(8L);
		entity.setUserId(1L);
		entity.setStatus("draft");
		entity.setIsPrivate(true);
		when(decks.findById(8L)).thenReturn(Optional.of(entity));
		when(actors.currentActorOrNull()).thenReturn(new Actor(1L, "owner", false));
		when(mapper.toModel(entity)).thenReturn(Deck.builder().id(8L).userId(1L)
				.status(com.deckbuilder.mtgdeckbuilder.model.DeckStatus.DRAFT).isPrivate(true).build());
		final DeckImportServiceImpl service = new DeckImportServiceImpl(decks, cards, cardRows, commanders, formats,
				deckService, validation, mock(PlatformTransactionManager.class), actors, mapper,
				new DeckAccessPolicy());

		final String oversized = "1 Lightning Bolt" + " ".repeat(100_000);
		assertThatThrownBy(() -> service.importDeck(8L, DeckImportMode.MERGE, oversized, true))
				.isInstanceOf(InvalidImportTextException.class);
	}
}
