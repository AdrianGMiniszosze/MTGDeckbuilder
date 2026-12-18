package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkCreatedDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkMetadataDTO;
import com.deckbuilder.apigenerator.openapi.api.model.IssueCountDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SharedCardDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SharedDeckDTO;
import com.deckbuilder.mtgdeckbuilder.model.CreatedShareLink;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import com.deckbuilder.mtgdeckbuilder.model.SharedDeck;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.List;
import java.util.Locale;

@Mapper(componentModel = "spring", uses = DeckValidationMapper.class)
public interface ShareLinkMapper {

	default DeckShareLinkCreatedDTO toCreatedDto(CreatedShareLink created) {
		if (created == null) {
			return null;
		}
		final DeckShareLink link = created.link();
		return DeckShareLinkCreatedDTO.builder()
			.id(link.getId().intValue())
			.token(created.token())
			.url(created.url())
			.created_at(link.getCreatedAt())
			.expires_at(link.getExpiresAt())
			.build();
	}

	default DeckShareLinkMetadataDTO toMetadataDto(DeckShareLink link) {
		if (link == null) {
			return null;
		}
		return DeckShareLinkMetadataDTO.builder()
			.id(link.getId().intValue())
			.created_at(link.getCreatedAt())
			.expires_at(link.getExpiresAt())
			.revoked_at(link.getRevokedAt())
			.active(link.isActive())
			.build();
	}

	default DeckShareLinkListResponseDTO toListDto(List<DeckShareLink> links) {
		return DeckShareLinkListResponseDTO.builder()
			.links(links == null ? List.of() : links.stream().map(this::toMetadataDto).toList())
			.build();
	}

	@Mapping(source = "deckName", target = "deck_name")
	@Mapping(source = "formatId", target = "format")
	@Mapping(source = "formatName", target = "format_name")
	@Mapping(source = "ownerUsername", target = "owner_username")
	@Mapping(source = "coverCardId", target = "cover_card_id")
	@Mapping(source = "coverArtCropUrl", target = "cover_art_crop_url")
	@Mapping(source = "commanderCardIds", target = "commander_card_ids")
	@Mapping(source = "companionCardId", target = "companion_card_id")
	@Mapping(source = "validation.validationStatus", target = "validation_status")
	@Mapping(source = "validation.issues", target = "issues")
	@Mapping(target = "issue_count", expression = "java(issueCount(view))")
	@Mapping(target = "main_board", expression = "java(getCardsBySection(view.getCards(), \"main\"))")
	@Mapping(target = "side_board", expression = "java(getCardsBySection(view.getCards(), \"sideboard\"))")
	@Mapping(target = "maybe_board", expression = "java(getCardsBySection(view.getCards(), \"maybeboard\"))")
	SharedDeckDTO toDto(SharedDeck view);

	@Mapping(source = "cardId", target = "card_id")
	@Mapping(source = "finish", target = "finish", qualifiedByName = "finishToDto")
	@Mapping(source = "cardName", target = "card_name")
	@Mapping(source = "manaCost", target = "mana_cost")
	@Mapping(source = "typeLine", target = "type_line")
	@Mapping(source = "cardType", target = "card_type")
	@Mapping(source = "imageUrl", target = "image_url")
	@Mapping(source = "artCropUrl", target = "art_crop_url")
	@Mapping(source = "cardSetCode", target = "set_code")
	@Mapping(source = "collectorNumber", target = "collector_number")
	@Mapping(source = "copiesLimit", target = "copies_limit")
	@Mapping(source = "oracleId", target = "oracle_id")
	SharedCardDTO toCardDto(Deck.CardInDeck card);

	default List<SharedCardDTO> getCardsBySection(List<Deck.CardInDeck> cards, String section) {
		if (cards == null) {
			return List.of();
		}
		return cards.stream()
			.filter(card -> section.equals(card.getSection()))
			.map(this::toCardDto)
			.toList();
	}

	@Named("finishToDto")
	default SharedCardDTO.Finish finishToDto(String finish) {
		if (finish == null) {
			return SharedCardDTO.Finish.NONFOIL;
		}
		return switch (finish.toLowerCase(Locale.ROOT)) {
			case "foil" -> SharedCardDTO.Finish.FOIL;
			case "etched" -> SharedCardDTO.Finish.ETCHED;
			default -> SharedCardDTO.Finish.NONFOIL;
		};
	}

	default IssueCountDTO issueCount(SharedDeck view) {
		if (view == null || view.getValidation() == null) {
			return null;
		}
		return IssueCountDTO.builder()
			.errors(view.getValidation().getErrors().size())
			.warnings(view.getValidation().getWarnings().size())
			.build();
	}
}
