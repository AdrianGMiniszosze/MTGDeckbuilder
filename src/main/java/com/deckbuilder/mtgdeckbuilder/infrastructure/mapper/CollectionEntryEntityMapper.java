package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Maps the persistence row to the domain model. Card/set summary fields are
 * intentionally ignored here; the service fills them after a batch lookup.
 */
@Mapper(componentModel = "spring")
public interface CollectionEntryEntityMapper {

	@BeanMapping(ignoreByDefault = true)
	@Mapping(target = "id", source = "id")
	@Mapping(target = "userId", source = "userId")
	@Mapping(target = "cardId", source = "cardId")
	@Mapping(target = "finish", source = "finish")
	@Mapping(target = "condition", source = "condition")
	@Mapping(target = "language", source = "language")
	@Mapping(target = "quantity", source = "quantity")
	@Mapping(target = "createdAt", source = "createdAt")
	@Mapping(target = "updatedAt", source = "updatedAt")
	CollectionEntry toModel(CollectionEntryEntity entity);

	@BeanMapping(ignoreByDefault = true)
	@Mapping(target = "id", source = "id")
	@Mapping(target = "userId", source = "userId")
	@Mapping(target = "cardId", source = "cardId")
	@Mapping(target = "finish", source = "finish")
	@Mapping(target = "condition", source = "condition")
	@Mapping(target = "language", source = "language")
	@Mapping(target = "quantity", source = "quantity")
	@Mapping(target = "createdAt", source = "createdAt")
	@Mapping(target = "updatedAt", source = "updatedAt")
	CollectionEntryEntity toEntity(CollectionEntry model);
}
