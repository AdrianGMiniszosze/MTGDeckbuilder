package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.FolderDTO;
import com.deckbuilder.mtgdeckbuilder.model.DeckFolder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface DeckFolderMapper {

	@Mapping(source = "userId", target = "user_id")
	@Mapping(source = "parentId", target = "parent_id")
	@Mapping(source = "created", target = "creation_date")
	@Mapping(source = "modified", target = "last_modification")
	FolderDTO toDto(DeckFolder folder);
}
