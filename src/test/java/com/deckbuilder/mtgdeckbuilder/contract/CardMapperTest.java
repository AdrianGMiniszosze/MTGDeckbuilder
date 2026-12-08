package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CardDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardFaceDTO;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CardMapper;
import com.deckbuilder.mtgdeckbuilder.model.Card;
import com.deckbuilder.mtgdeckbuilder.model.CardFace;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Covers the real MapStruct conversions. Database rarity values are lowercase
 * while the generated enum constants are uppercase, so these tests exist to
 * stop a regression back to {@code Enum.valueOf}.
 */
@DisplayName("Card Mapper Tests")
class CardMapperTest {

	private final CardMapper mapper = Mappers.getMapper(CardMapper.class);

	@Test
	@DisplayName("Should map the lowercase rarity stored in the database")
	void shouldMapLowercaseRarity() {
		final CardDTO dto = this.mapper.toDto(card("common"));

		assertThat(dto.getRarity()).isEqualTo(CardDTO.Rarity.COMMON);
	}

	@Test
	@DisplayName("Should map Scryfall's bonus rarity")
	void shouldMapBonusRarity() {
		final CardDTO dto = this.mapper.toDto(card("bonus"));

		assertThat(dto.getRarity()).isEqualTo(CardDTO.Rarity.BONUS);
	}

	@Test
	@DisplayName("Should ignore case and surrounding spaces")
	void shouldIgnoreCaseAndSpaces() {
		final CardDTO dto = this.mapper.toDto(card("  RARE  "));

		assertThat(dto.getRarity()).isEqualTo(CardDTO.Rarity.RARE);
	}

	@Test
	@DisplayName("Should keep a null rarity")
	void shouldKeepNullRarity() {
		assertThat(this.mapper.rarityToDto(null)).isNull();
	}

	@Test
	@DisplayName("Should fall back to special for an unknown rarity")
	void shouldFallBackToSpecialForUnknownRarity() {
		assertThat(this.mapper.toDto(card("foil-only")).getRarity()).isEqualTo(CardDTO.Rarity.SPECIAL);
	}

	@Test
	@DisplayName("Should store the lowercase enum value in the database")
	void shouldStoreLowercaseRarity() {
		final Card card = this.mapper.toEntity(dto(CardDTO.Rarity.COMMON));

		assertThat(card.getRarity()).isEqualTo("common");
	}

	@Test
	@DisplayName("Should map a null rarity back to null")
	void shouldMapNullRarityBackToNull() {
		assertThat(this.mapper.rarityToString(null)).isNull();
	}

	@Test
	@DisplayName("Should map the set metadata and card faces")
	void shouldMapSetMetadataAndFaces() throws Exception {
		final JsonNode imageUris = new ObjectMapper().readTree("{\"normal\":\"https://example.com/front.png\"}");
		final CardFace face = CardFace.builder()
			.faceIndex((short) 0)
			.name("Front")
			.manaCost("{R}")
			.typeLine("Instant")
			.oracleText("Deals 3 damage.")
			.power("1")
			.toughness("1")
			.loyalty("3")
			.defense("4")
			.imageUris(imageUris)
			.build();
		final Card card = card("rare").toBuilder()
			.cardSetId(10L)
			.cardSetName("Dominaria United")
			.cardSetCode("DMU")
			.releasedAt(LocalDate.of(2022, 9, 9))
			.loyalty("5")
			.layout("split")
			.faces(List.of(face))
			.build();

		final CardDTO dto = this.mapper.toDto(card);

		assertThat(dto.getSet_name()).isEqualTo("Dominaria United");
		assertThat(dto.getSet_code()).isEqualTo("DMU");
		assertThat(dto.getReleased_at()).isEqualTo(LocalDate.of(2022, 9, 9));
		assertThat(dto.getLoyalty()).isEqualTo("5");
		assertThat(dto.getLayout()).isEqualTo("split");
		assertThat(dto.getCard_faces()).hasSize(1);
		assertThat(dto.getCard_faces().getFirst().getName()).isEqualTo("Front");
		assertThat(dto.getCard_faces().getFirst().getLoyalty()).isEqualTo("3");
		assertThat(dto.getCard_faces().getFirst().getDefense()).isEqualTo("4");
		assertThat(dto.getCard_faces().getFirst().getImage_url()).isEqualTo("https://example.com/front.png");
	}

	@Test
	@DisplayName("Should leave loyalty and defense null when the model has none")
	void shouldLeaveLoyaltyAndDefenseNull() {
		final CardDTO dto = this.mapper.toDto(card("common"));

		assertThat(dto.getLoyalty()).isNull();
		assertThat(dto.getLayout()).isNull();
	}

	@Test
	@DisplayName("Should leave the face image empty when the JSON has no normal image")
	void shouldLeaveFaceImageEmpty() throws Exception {
		final CardFace withoutImage = CardFace.builder().faceIndex((short) 0).name("Front").manaCost("").build();
		final CardFace missingNormal = CardFace.builder().faceIndex((short) 1).name("Back").manaCost("")
			.imageUris(new ObjectMapper().readTree("{}")).build();
		final CardFace nullNormal = CardFace.builder().faceIndex((short) 2).name("Back").manaCost("")
			.imageUris(new ObjectMapper().readTree("{\"normal\":null}")).build();

		final List<CardFaceDTO> dtos = this.mapper.toCardFaceDtos(List.of(withoutImage, missingNormal, nullNormal));

		assertThat(dtos).hasSize(3);
		assertThat(dtos).extracting(CardFaceDTO::getImage_url).containsOnlyNulls();
	}

	private static Card card(String rarity) {
		return Card.builder()
			.name("Ragged Playmate")
			.typeLine("Creature — Rabbit")
			.cardType("Creature")
			.rarity(rarity)
			.cardText("")
			.imageUrl("https://example.com/card.png")
			.language("en")
			.cmc(1)
			.build();
	}

	private static CardDTO dto(CardDTO.Rarity rarity) {
		return CardDTO.builder()
			.card_name("Ragged Playmate")
			.cmc(1)
			.type_line("Creature")
			.card_type("Creature")
			.rarity(rarity)
			.card_text("")
			.image_url("https://example.com/card.png")
			.language("en")
			.build();
	}
}
