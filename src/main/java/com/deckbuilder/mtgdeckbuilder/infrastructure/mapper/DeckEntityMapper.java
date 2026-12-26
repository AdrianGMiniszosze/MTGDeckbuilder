package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;

import java.util.List;

@Mapper(componentModel = "spring", uses = {CardInDeckEntityMapper.class})
public interface DeckEntityMapper {

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "shareUrl", ignore = true)
	@Mapping(target = "folderId", ignore = true)
	@Mapping(target = "coverCardId", ignore = true)
	@Mapping(target = "coverCard", ignore = true)
	@Mapping(target = "coverManual", ignore = true)
	@Mapping(target = "version", ignore = true)
	@Mapping(target = "publishedAt", ignore = true)
	@Mapping(target = "submittedAt", ignore = true)
	@Mapping(target = "reviewedAt", ignore = true)
	@Mapping(target = "reviewedBy", ignore = true)
	@Mapping(target = "reviewNote", ignore = true)
	@Mapping(target = "status", ignore = true)
	@Mapping(target = "cards", ignore = true)
	DeckEntity toEntity(Deck model);

	/**
	 * Copies an update onto the already-managed entity. The collection is
	 * ignored on purpose: merging a fresh {@link DeckEntity} whose {@code cards}
	 * list is empty would make {@code orphanRemoval} delete every stored row.
	 * Deck contents are replaced explicitly by {@code DeckServiceImpl}.
	 */
	@Mapping(target = "id", ignore = true)
	@Mapping(target = "created", ignore = true)
	@Mapping(target = "cards", ignore = true)
	@Mapping(target = "coverCard", ignore = true)
	@Mapping(target = "coverManual", ignore = true)
	@Mapping(target = "version", ignore = true)
	@Mapping(target = "parentDeckId", ignore = true)
	@Mapping(target = "userId", ignore = true)
	@Mapping(target = "shareUrl", ignore = true)
	@Mapping(target = "folderId", ignore = true)
	@Mapping(target = "coverCardId", ignore = true)
	@Mapping(target = "companionCardId", ignore = true)
	@Mapping(target = "publishedAt", ignore = true)
	@Mapping(target = "submittedAt", ignore = true)
	@Mapping(target = "reviewedAt", ignore = true)
	@Mapping(target = "reviewedBy", ignore = true)
	@Mapping(target = "reviewNote", ignore = true)
	@Mapping(target = "status", ignore = true)
	void updateEntity(Deck model, @MappingTarget DeckEntity entity);

	// companionCardId maps by name; updates ignore it so PUT preserves the stored
	// companion. Commanders live in deck_commander and are attached by DeckServiceImpl.
	@Mapping(target = "cards", ignore = true)
	@Mapping(target = "commanderCardIds", ignore = true)
	@Mapping(target = "coverArtCropUrl", ignore = true)
	@Mapping(target = "status", source = "status", qualifiedByName = "dbToStatus")
	Deck toModel(DeckEntity entity);

	List<DeckEntity> toEntityList(List<Deck> models);

	List<Deck> toModelList(List<DeckEntity> entities);

	@Named("dbToStatus")
	default DeckStatus dbToStatus(String status) {
		return DeckStatus.fromValue(status);
	}
}
