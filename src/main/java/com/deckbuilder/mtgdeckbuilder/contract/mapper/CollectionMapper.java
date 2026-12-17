package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryRequestDTO;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;

@Mapper(componentModel = "spring")
public interface CollectionMapper {

	@Mapping(target = "id", source = "id")
	@Mapping(target = "card_id", source = "cardId")
	@Mapping(target = "card_name", source = "cardName")
	@Mapping(target = "set_id", source = "cardSetId")
	@Mapping(target = "set_name", source = "setName")
	@Mapping(target = "set_code", source = "setCode")
	@Mapping(target = "collector_number", source = "collectorNumber")
	@Mapping(target = "rarity", source = "rarity", qualifiedByName = "rarityToDto")
	@Mapping(target = "image_url", source = "imageUrl")
	@Mapping(target = "mana_cost", source = "manaCost")
	@Mapping(target = "cmc", source = "cmc")
	@Mapping(target = "type_line", source = "typeLine")
	@Mapping(target = "finish", source = "finish", qualifiedByName = "finishToDto")
	@Mapping(target = "condition", source = "condition", qualifiedByName = "conditionToDto")
	@Mapping(target = "language", source = "language")
	@Mapping(target = "quantity", source = "quantity")
	@Mapping(target = "updated_at", source = "updatedAt", qualifiedByName = "updatedAtToDto")
	CollectionEntryDTO toDto(CollectionEntry entry);

	List<CollectionEntryDTO> toDtoList(List<CollectionEntry> entries);

	/**
	 * Builds the domain input from the request. Defaults are applied by the
	 * service so an omitted finish/condition/language is consistent with the
	 * database defaults.
	 */
	default CollectionEntry toModel(CollectionEntryRequestDTO dto) {
		if (dto == null) {
			return null;
		}
		return CollectionEntry.builder()
			.cardId(dto.getCard_id() == null ? null : dto.getCard_id().longValue())
			.quantity(dto.getQuantity())
			.finish(dto.getFinish() == null ? null : dto.getFinish().getValue())
			.condition(dto.getCondition() == null ? null : dto.getCondition().getValue())
			.language(dto.getLanguage())
			.build();
	}

	/**
	 * The generator maps {@code date-time} to {@link LocalDateTime}; normalize
	 * the stored instant to UTC so Jackson serializes it with an explicit
	 * {@code Z} offset.
	 */
	@Named("updatedAtToDto")
	default LocalDateTime updatedAtToDto(OffsetDateTime updatedAt) {
		if (updatedAt == null) {
			return null;
		}
		return updatedAt.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
	}

	@Named("rarityToDto")
	default CollectionEntryDTO.Rarity rarityToDto(String rarity) {
		if (rarity == null) {
			return null;
		}
		final String normalized = rarity.trim().toLowerCase(Locale.ROOT);
		for (final CollectionEntryDTO.Rarity value : CollectionEntryDTO.Rarity.values()) {
			if (value.getValue().equals(normalized)) {
				return value;
			}
		}
		return CollectionEntryDTO.Rarity.SPECIAL;
	}

	@Named("finishToDto")
	default CollectionEntryDTO.Finish finishToDto(String finish) {
		if (finish == null) {
			return null;
		}
		final String normalized = finish.trim().toLowerCase(Locale.ROOT);
		for (final CollectionEntryDTO.Finish value : CollectionEntryDTO.Finish.values()) {
			if (value.getValue().equals(normalized)) {
				return value;
			}
		}
		return null;
	}

	@Named("conditionToDto")
	default CollectionEntryDTO.Condition conditionToDto(String condition) {
		if (condition == null) {
			return null;
		}
		final String normalized = condition.trim().toLowerCase(Locale.ROOT);
		for (final CollectionEntryDTO.Condition value : CollectionEntryDTO.Condition.values()) {
			if (value.getValue().equals(normalized)) {
				return value;
			}
		}
		return null;
	}
}
