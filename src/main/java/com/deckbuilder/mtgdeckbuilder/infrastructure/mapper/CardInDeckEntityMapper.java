package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.model.Deck.CardInDeck;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface CardInDeckEntityMapper {
	@Mapping(target = "deck", ignore = true)
	@Mapping(target = "addedAt", ignore = true)
	CardInDeckEntity toEntity(CardInDeck model);

	@Mapping(target = "cardName", ignore = true)
	@Mapping(target = "manaCost", ignore = true)
	@Mapping(target = "cmc", ignore = true)
	@Mapping(target = "typeLine", ignore = true)
	@Mapping(target = "cardType", ignore = true)
	@Mapping(target = "rarity", ignore = true)
	@Mapping(target = "power", ignore = true)
	@Mapping(target = "toughness", ignore = true)
	@Mapping(target = "imageUrl", ignore = true)
	@Mapping(target = "artCropUrl", ignore = true)
	@Mapping(target = "layout", ignore = true)
	@Mapping(target = "cardSetCode", ignore = true)
	@Mapping(target = "collectorNumber", ignore = true)
	@Mapping(target = "copiesLimit", ignore = true)
	@Mapping(target = "oracleId", ignore = true)
	CardInDeck toModel(CardInDeckEntity entity);

	List<CardInDeckEntity> toEntityList(List<CardInDeck> models);

	List<CardInDeck> toModelList(List<CardInDeckEntity> entities);
}
