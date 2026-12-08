package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckFolderEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface DeckFolderEntityMapper {

	DeckFolder toModel(DeckFolderEntity entity);
}
