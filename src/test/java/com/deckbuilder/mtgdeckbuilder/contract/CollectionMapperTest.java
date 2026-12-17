package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryRequestDTO;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CollectionMapper;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Collection Mapper Tests")
class CollectionMapperTest {

	private final CollectionMapper mapper = Mappers.getMapper(CollectionMapper.class);

	@Test
	@DisplayName("Should map the entry and card summary to the response")
	void shouldMapEntryToDto() {
		final CollectionEntry entry = CollectionEntry.builder()
			.id(10L)
			.userId(1L)
			.cardId(5L)
			.cardName("Lightning Bolt")
			.cardSetId(7L)
			.setName("Dominaria United")
			.setCode("DMU")
			.collectorNumber("001")
			.rarity("mythic")
			.imageUrl("https://example.com/bolt.jpg")
			.manaCost("{R}")
			.cmc(1)
			.typeLine("Instant")
			.finish("foil")
			.condition("lightly_played")
			.language("en")
			.quantity(4)
			.updatedAt(OffsetDateTime.parse("2026-01-02T05:04:00+02:00"))
			.build();

		final CollectionEntryDTO dto = this.mapper.toDto(entry);

		assertThat(dto.getId()).isEqualTo(10);
		assertThat(dto.getCard_id()).isEqualTo(5);
		assertThat(dto.getCard_name()).isEqualTo("Lightning Bolt");
		assertThat(dto.getSet_id()).isEqualTo(7);
		assertThat(dto.getSet_name()).isEqualTo("Dominaria United");
		assertThat(dto.getSet_code()).isEqualTo("DMU");
		assertThat(dto.getRarity()).isEqualTo(CollectionEntryDTO.Rarity.MYTHIC);
		assertThat(dto.getFinish()).isEqualTo(CollectionEntryDTO.Finish.FOIL);
		assertThat(dto.getCondition()).isEqualTo(CollectionEntryDTO.Condition.LIGHTLY_PLAYED);
		assertThat(dto.getQuantity()).isEqualTo(4);
		assertThat(dto.getUpdated_at()).isEqualTo(LocalDateTime.of(2026, 1, 2, 3, 4));
		assertThat(this.mapper.updatedAtToDto(null)).isNull();
	}

	@Test
	@DisplayName("Should map the request onto a partial domain entry")
	void shouldMapRequestToModel() {
		final CollectionEntry entry = this.mapper.toModel(CollectionEntryRequestDTO.builder()
			.card_id(5)
			.quantity(3)
			.finish(CollectionEntryRequestDTO.Finish.ETCHED)
			.condition(CollectionEntryRequestDTO.Condition.MINT)
			.language("es")
			.build());

		assertThat(entry.getCardId()).isEqualTo(5L);
		assertThat(entry.getQuantity()).isEqualTo(3);
		assertThat(entry.getFinish()).isEqualTo("etched");
		assertThat(entry.getCondition()).isEqualTo("mint");
		assertThat(entry.getLanguage()).isEqualTo("es");
	}

	@Test
	@DisplayName("Should keep omitted request identity fields null for the service defaults")
	void shouldKeepOmittedIdentityNull() {
		final CollectionEntry entry = this.mapper.toModel(CollectionEntryRequestDTO.builder()
			.card_id(5)
			.quantity(1)
			.build());

		assertThat(entry.getFinish()).isNull();
		assertThat(entry.getCondition()).isNull();
		assertThat(entry.getLanguage()).isNull();
	}

	@Test
	@DisplayName("Should convert every enum value and fall back for unknown rarity")
	void shouldConvertEnumValues() {
		assertThat(this.mapper.rarityToDto("common")).isEqualTo(CollectionEntryDTO.Rarity.COMMON);
		assertThat(this.mapper.rarityToDto("  SPECIAL ")).isEqualTo(CollectionEntryDTO.Rarity.SPECIAL);
		assertThat(this.mapper.rarityToDto("unknown")).isEqualTo(CollectionEntryDTO.Rarity.SPECIAL);
		assertThat(this.mapper.rarityToDto(null)).isNull();

		assertThat(this.mapper.finishToDto("nonfoil")).isEqualTo(CollectionEntryDTO.Finish.NONFOIL);
		assertThat(this.mapper.finishToDto("etched")).isEqualTo(CollectionEntryDTO.Finish.ETCHED);
		assertThat(this.mapper.finishToDto("unknown")).isNull();
		assertThat(this.mapper.finishToDto(null)).isNull();

		assertThat(this.mapper.conditionToDto("near_mint"))
			.isEqualTo(CollectionEntryDTO.Condition.NEAR_MINT);
		assertThat(this.mapper.conditionToDto("damaged")).isEqualTo(CollectionEntryDTO.Condition.DAMAGED);
		assertThat(this.mapper.conditionToDto("unknown")).isNull();
		assertThat(this.mapper.conditionToDto(null)).isNull();
	}

	@Test
	@DisplayName("Should map lists and tolerate null")
	void shouldMapLists() {
		assertThat(this.mapper.toDtoList(null)).isNull();
		assertThat(this.mapper.toDtoList(List.of())).isEmpty();
		assertThat(this.mapper.toModel(null)).isNull();
	}
}
