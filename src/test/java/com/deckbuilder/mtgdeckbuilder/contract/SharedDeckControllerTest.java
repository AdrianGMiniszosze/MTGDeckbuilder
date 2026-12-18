package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.DeckCopyRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SharedDeckDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckShareLinkService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.ShareLinkMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.SharedDeck;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Shared Deck Controller Tests")
class SharedDeckControllerTest {

	@Mock
	private DeckShareLinkService deckShareLinkService;

	@Mock
	private ShareLinkMapper shareLinkMapper;

	@Mock
	private DeckMapper deckMapper;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@InjectMocks
	private SharedDeckController controller;

	private static final Actor ACTOR = new Actor(1L, "user", false);

	@BeforeEach
	void setUp() {
	}

	@Test
	@DisplayName("Should return a no-store sanitized shared deck view")
	void shouldGetSharedDeck() {
		final SharedDeck view = SharedDeck.builder().deckName("Shared").formatId(1L).build();
		final SharedDeckDTO dto = SharedDeckDTO.builder().deck_name("Shared").format(1).build();
		when(this.deckShareLinkService.readShared("token")).thenReturn(view);
		when(this.shareLinkMapper.toDto(view)).thenReturn(dto);

		final ResponseEntity<SharedDeckDTO> response = this.controller.getSharedDeck("token");

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(response.getBody()).isSameAs(dto);
	}

	@Test
	@DisplayName("Should copy a shared deck with optional body and return 201 no-store")
	void shouldCopySharedDeck() {
		final Deck copy = Deck.builder().id(9L).name("Copy of Shared").userId(1L).formatId(1L).version(1L)
			.status(DeckStatus.DRAFT).build();
		final DeckValidationResult validation = DeckValidationResult.builder().deckId(9L)
			.status(DeckStatus.DRAFT).validationStatus(ValidationStatus.LEGAL).issues(List.of()).build();
		final DeckService.DeckWithValidation result = new DeckService.DeckWithValidation(copy, validation);
		final DeckDTO dto = DeckDTO.builder().id(9).deck_name("Copy of Shared").user_id(1).format(1)
			.creation_date(LocalDateTime.now()).last_modification(LocalDateTime.now()).build();
		when(this.currentActorProvider.requireActor()).thenReturn(ACTOR);
		when(this.deckShareLinkService.copyShared("token", null, 1L)).thenReturn(result);
		when(this.deckShareLinkService.copyShared("token", "Named", 1L)).thenReturn(result);
		when(this.deckMapper.toDeckDTO(eq(copy), any(DeckValidationResult.class))).thenReturn(dto);

		final ResponseEntity<DeckDTO> response = this.controller.copySharedDeck("token", null);
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
		assertThat(response.getBody()).isSameAs(dto);

		this.controller.copySharedDeck("token", DeckCopyRequestDTO.builder().deck_name("Named").build());
		verify(this.deckShareLinkService).copyShared("token", "Named", 1L);
	}
}
