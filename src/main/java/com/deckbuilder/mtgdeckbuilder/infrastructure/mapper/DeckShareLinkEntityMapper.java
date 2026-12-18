package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckShareLinkEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface DeckShareLinkEntityMapper {

	@Mapping(target = "active", expression = "java(false)")
	DeckShareLink toModel(DeckShareLinkEntity entity);
}
