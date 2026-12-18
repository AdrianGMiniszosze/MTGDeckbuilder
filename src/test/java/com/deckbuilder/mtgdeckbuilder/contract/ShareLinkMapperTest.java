package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkMetadataDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SharedCardDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SharedDeckDTO;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckValidationMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.ShareLinkMapper;
import com.deckbuilder.mtgdeckbuilder.model.CreatedShareLink;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.SharedDeck;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Share Link Mapper Tests")
class ShareLinkMapperTest {

	private final ShareLinkMapper mapper = Mappers.getMapper(ShareLinkMapper.class);

	@BeforeEach
	void wireValidationMapper() {
		ReflectionTestUtils.setField(this.mapper, "deckValidationMapper",
				Mappers.getMapper(DeckValidationMapper.class));
	}

	@Test
	@DisplayName("Should map created, metadata and list share-link responses without tokens in metadata")
	void mapsShareLinkPayloads() {
		final LocalDateTime now = LocalDateTime.of(2026, 12, 18, 10, 0);
		final DeckShareLink link = DeckShareLink.builder().id(5L).deckId(1L).createdAt(now).expiresAt(now.plusDays(5))
			.revokedAt(now.plusHours(1)).active(false).build();
		final var created = this.mapper.toCreatedDto(new CreatedShareLink(link, "raw-token", "https://share/raw-token"));
		assertThat(created.getId()).isEqualTo(5);
		assertThat(created.getToken()).isEqualTo("raw-token");
		assertThat(created.getUrl()).isEqualTo("https://share/raw-token");
		assertThat(created.getCreated_at()).isEqualTo(now);
		assertThat(created.getExpires_at()).isEqualTo(now.plusDays(5));

		final DeckShareLinkMetadataDTO metadata = this.mapper.toMetadataDto(link);
		assertThat(metadata.getId()).isEqualTo(5);
		assertThat(metadata.getActive()).isFalse();
		assertThat(metadata.getRevoked_at()).isEqualTo(now.plusHours(1));

		final DeckShareLinkListResponseDTO list = this.mapper.toListDto(List.of(link));
		assertThat(list.getLinks()).containsExactly(metadata);
		assertThat(this.mapper.toListDto(null).getLinks()).isEmpty();
		assertThat(this.mapper.toCreatedDto(null)).isNull();
		assertThat(this.mapper.toMetadataDto(null)).isNull();
	}

	@Test
	@DisplayName("Should map sanitized shared deck fields, boards, finishes and diagnosis")
	void mapsSharedDeck() {
		final UUID oracle = UUID.randomUUID();
		final Deck.CardInDeck main = Deck.CardInDeck.builder().id(10L).cardId(1L).deckId(99L).quantity(4)
			.section("main").finish("foil").cardName("Bolt").manaCost("{R}").cmc(1).typeLine("Instant")
			.cardType("Instant").rarity("common").power("1").toughness("1").imageUrl("https://img")
			.artCropUrl("https://art").layout("normal").cardSetCode("TST").collectorNumber("1").copiesLimit(4)
			.oracleId(oracle).build();
		final Deck.CardInDeck side = new Deck.CardInDeck(11L, 2L, 99L, 2, "sideboard", "etched");
		final Deck.CardInDeck maybe = new Deck.CardInDeck(12L, 3L, 99L, 1, "maybeboard", "unknown");
		final DeckValidationResult validation = DeckValidationResult.builder().deckId(99L)
			.validationStatus(ValidationStatus.ILLEGAL)
			.issues(List.of(DeckIssue.builder().severity(IssueSeverity.ERROR).code(DeckIssueCode.CARD_BANNED)
				.message("Banned").cardId(1L).section("main").build()))
			.build();
		final SharedDeck view = SharedDeck.builder().deckName("Shared").description("Desc").tournament("T")
			.formatId(2L).formatName("Casual").ownerUsername("owner").coverCardId(1L).coverArtCropUrl("https://art")
			.commanderCardIds(List.of(2L)).companionCardId(3L).cards(List.of(main, side, maybe))
			.validation(validation).build();

		final SharedDeckDTO dto = this.mapper.toDto(view);

		assertThat(dto.getDeck_name()).isEqualTo("Shared");
		assertThat(dto.getFormat()).isEqualTo(2);
		assertThat(dto.getFormat_name()).isEqualTo("Casual");
		assertThat(dto.getOwner_username()).isEqualTo("owner");
		assertThat(dto.getCommander_card_ids()).containsExactly(2);
		assertThat(dto.getCompanion_card_id()).isEqualTo(3);
		assertThat(dto.getMain_board()).singleElement().satisfies(card -> {
			assertThat(card.getCard_id()).isEqualTo(1);
			assertThat(card.getFinish()).isEqualTo(SharedCardDTO.Finish.FOIL);
			assertThat(card.getCard_name()).isEqualTo("Bolt");
			assertThat(card.getSet_code()).isEqualTo("TST");
			assertThat(card.getCollector_number()).isEqualTo("1");
			assertThat(card.getOracle_id()).isEqualTo(oracle.toString());
		});
		assertThat(dto.getSide_board()).singleElement()
			.satisfies(card -> assertThat(card.getFinish()).isEqualTo(SharedCardDTO.Finish.ETCHED));
		assertThat(dto.getMaybe_board()).singleElement()
			.satisfies(card -> assertThat(card.getFinish()).isEqualTo(SharedCardDTO.Finish.NONFOIL));
		assertThat(dto.getValidation_status()).isEqualTo(SharedDeckDTO.Validation_status.ILLEGAL);
		assertThat(dto.getIssue_count().getErrors()).isEqualTo(1);
		assertThat(dto.getIssue_count().getWarnings()).isZero();
		assertThat(dto.getIssues()).hasSize(1);
	}

	@Test
	@DisplayName("Should handle null boards, diagnosis and non-mana cards")
	void mapsEmptySharedDeck() {
		final SharedDeck view = SharedDeck.builder().deckName("Empty").formatId(1L).cards(null)
			.validation(null).build();
		final SharedDeckDTO dto = this.mapper.toDto(view);
		assertThat(dto.getMain_board()).isEmpty();
		assertThat(dto.getSide_board()).isEmpty();
		assertThat(dto.getMaybe_board()).isEmpty();
		assertThat(dto.getIssue_count()).isNull();
		assertThat(dto.getValidation_status()).isNull();
		assertThat(this.mapper.issueCount(null)).isNull();

		final Deck.CardInDeck card = Deck.CardInDeck.builder().cardId(1L).quantity(1).finish(null).build();
		assertThat(this.mapper.toCardDto(card).getFinish()).isEqualTo(SharedCardDTO.Finish.NONFOIL);
		card.setFinish("unknown");
		assertThat(this.mapper.toCardDto(card).getFinish()).isEqualTo(SharedCardDTO.Finish.NONFOIL);
		assertThat(this.mapper.getCardsBySection(null, "main")).isEmpty();
	}
}
