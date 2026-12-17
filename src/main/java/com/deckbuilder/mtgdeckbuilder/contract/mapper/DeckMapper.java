package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.CardDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.IssueCountDTO;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.Deck.CardInDeck;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.util.Arrays;
import java.util.List;

@Mapper(componentModel = "spring", uses = DeckValidationMapper.class)
public interface DeckMapper {
	@Mapping(source = "name", target = "deck_name")
	@Mapping(source = "parentDeckId", target = "parent_deck_id")
	@Mapping(source = "folderId", target = "folder_id")
	@Mapping(source = "coverCardId", target = "cover_card_id")
	@Mapping(source = "coverArtCropUrl", target = "cover_art_crop_url")
	@Mapping(source = "created", target = "creation_date")
	@Mapping(source = "formatId", target = "format")
	@Mapping(source = "modified", target = "last_modification")
	@Mapping(source = "userId", target = "user_id")
	@Mapping(source = "shareUrl", target = "share_url")
	@Mapping(source = "commanderCardIds", target = "commander_card_ids")
	@Mapping(source = "companionCardId", target = "companion_card_id")
	@Mapping(source = "cards", target = "deck_contents")
	@Mapping(source = "submittedAt", target = "submitted_at")
	@Mapping(source = "reviewedAt", target = "reviewed_at")
	@Mapping(source = "reviewNote", target = "review_note")
	@Mapping(target = "validation_status", ignore = true)
	@Mapping(target = "issue_count", ignore = true)
	@Mapping(target = "issues", ignore = true)
	DeckDTO toDeckDTO(Deck deck);

	/**
	 * Single-deck response with the calculated diagnosis attached.
	 */
	@Mapping(source = "deck.name", target = "deck_name")
	@Mapping(source = "deck.parentDeckId", target = "parent_deck_id")
	@Mapping(source = "deck.folderId", target = "folder_id")
	@Mapping(source = "deck.coverCardId", target = "cover_card_id")
	@Mapping(source = "deck.coverArtCropUrl", target = "cover_art_crop_url")
	@Mapping(source = "deck.created", target = "creation_date")
	@Mapping(source = "deck.formatId", target = "format")
	@Mapping(source = "deck.modified", target = "last_modification")
	@Mapping(source = "deck.userId", target = "user_id")
	@Mapping(source = "deck.shareUrl", target = "share_url")
	@Mapping(source = "deck.commanderCardIds", target = "commander_card_ids")
	@Mapping(source = "deck.companionCardId", target = "companion_card_id")
	@Mapping(source = "deck.status", target = "status")
	@Mapping(source = "deck.cards", target = "deck_contents")
	@Mapping(source = "deck.submittedAt", target = "submitted_at")
	@Mapping(source = "deck.reviewedAt", target = "reviewed_at")
	@Mapping(source = "deck.reviewNote", target = "review_note")
	@Mapping(source = "validation.validationStatus", target = "validation_status")
	@Mapping(source = "validation.issues", target = "issues")
	@Mapping(target = "issue_count", expression = "java(issueCount(validation))")
	DeckDTO toDeckDTO(Deck deck, DeckValidationResult validation);

	@Mapping(source = "deck_name", target = "name")
	@Mapping(source = "parent_deck_id", target = "parentDeckId")
	@Mapping(source = "creation_date", target = "created")
	@Mapping(source = "format", target = "formatId")
	@Mapping(source = "last_modification", target = "modified")
	@Mapping(source = "user_id", target = "userId")
	@Mapping(source = "share_url", target = "shareUrl")
	@Mapping(source = "commander_card_ids", target = "commanderCardIds")
	@Mapping(source = "deck_contents", target = "cards")
	@Mapping(target = "version", ignore = true)
	@Mapping(target = "companionCardId", ignore = true)
	@Mapping(target = "folderId", ignore = true)
	@Mapping(target = "coverCardId", ignore = true)
	@Mapping(target = "coverArtCropUrl", ignore = true)
	@Mapping(target = "isPrivate", ignore = true)
	@Mapping(target = "status", ignore = true)
	@Mapping(target = "publishedAt", ignore = true)
	@Mapping(target = "submittedAt", ignore = true)
	@Mapping(target = "reviewedAt", ignore = true)
	@Mapping(target = "reviewedBy", ignore = true)
	@Mapping(target = "reviewNote", ignore = true)
	Deck toDeck(DeckDTO deckDTO);

	// Complete deck mappings
	@Mapping(source = "name", target = "deck_name")
	@Mapping(source = "parentDeckId", target = "parent_deck_id")
	@Mapping(source = "folderId", target = "folder_id")
	@Mapping(source = "coverCardId", target = "cover_card_id")
	@Mapping(source = "coverArtCropUrl", target = "cover_art_crop_url")
	@Mapping(source = "created", target = "creation_date")
	@Mapping(source = "formatId", target = "format")
	@Mapping(source = "modified", target = "last_modification")
	@Mapping(source = "userId", target = "user_id")
	@Mapping(source = "shareUrl", target = "share_url")
	@Mapping(source = "commanderCardIds", target = "commander_card_ids")
	@Mapping(source = "companionCardId", target = "companion_card_id")
	@Mapping(source = "submittedAt", target = "submitted_at")
	@Mapping(source = "reviewedAt", target = "reviewed_at")
	@Mapping(target = "validation_status", ignore = true)
	@Mapping(target = "issue_count", ignore = true)
	@Mapping(target = "issues", ignore = true)
	@Mapping(target = "review_note", ignore = true)
	@Mapping(target = "main_board", expression = "java(getCardsBySection(deck.getCards(), \"main\"))")
	@Mapping(target = "side_board", expression = "java(getCardsBySection(deck.getCards(), \"sideboard\"))")
	@Mapping(target = "maybe_board", expression = "java(getCardsBySection(deck.getCards(), \"maybeboard\"))")
	CompleteDeckDTO toCompleteDeckDTO(Deck deck);

	/**
	 * Single-deck response with the calculated diagnosis attached.
	 */
	@Mapping(source = "deck.name", target = "deck_name")
	@Mapping(source = "deck.parentDeckId", target = "parent_deck_id")
	@Mapping(source = "deck.folderId", target = "folder_id")
	@Mapping(source = "deck.coverCardId", target = "cover_card_id")
	@Mapping(source = "deck.coverArtCropUrl", target = "cover_art_crop_url")
	@Mapping(source = "deck.created", target = "creation_date")
	@Mapping(source = "deck.formatId", target = "format")
	@Mapping(source = "deck.modified", target = "last_modification")
	@Mapping(source = "deck.userId", target = "user_id")
	@Mapping(source = "deck.shareUrl", target = "share_url")
	@Mapping(source = "deck.commanderCardIds", target = "commander_card_ids")
	@Mapping(source = "deck.companionCardId", target = "companion_card_id")
	@Mapping(source = "deck.status", target = "status")
	@Mapping(source = "deck.submittedAt", target = "submitted_at")
	@Mapping(source = "deck.reviewedAt", target = "reviewed_at")
	@Mapping(target = "review_note", expression = "java(includeReviewNote ? deck.getReviewNote() : null)")
	@Mapping(source = "validation.validationStatus", target = "validation_status")
	@Mapping(source = "validation.issues", target = "issues")
	@Mapping(target = "issue_count", expression = "java(issueCount(validation))")
	@Mapping(target = "main_board", expression = "java(getCardsBySection(deck.getCards(), \"main\"))")
	@Mapping(target = "side_board", expression = "java(getCardsBySection(deck.getCards(), \"sideboard\"))")
	@Mapping(target = "maybe_board", expression = "java(getCardsBySection(deck.getCards(), \"maybeboard\"))")
	CompleteDeckDTO toCompleteDeckDTO(Deck deck, DeckValidationResult validation, boolean includeReviewNote);

	/**
	 * Counts issues for the summary. Null validation yields no counts.
	 */
	default IssueCountDTO issueCount(DeckValidationResult validation) {
		if (validation == null) {
			return null;
		}
		return IssueCountDTO.builder().errors(validation.getErrors().size())
			.warnings(validation.getWarnings().size()).build();
	}

	List<CompleteDeckDTO> toCompleteDecksDTO(List<Deck> decks);

	@Mapping(source = "userId", target = "user_id")
	@Mapping(source = "ownerUsername", target = "owner_username")
	@Mapping(source = "deckName", target = "deck_name")
	@Mapping(source = "formatId", target = "format")
	@Mapping(source = "folderId", target = "folder_id")
	@Mapping(source = "coverCardId", target = "cover_card_id")
	@Mapping(source = "coverArtCropUrl", target = "cover_art_crop_url")
	@Mapping(source = "created", target = "creation_date")
	@Mapping(source = "modified", target = "last_modification")
	@Mapping(source = "submittedAt", target = "submitted_at")
	@Mapping(source = "errorCount", target = "error_count")
	@Mapping(source = "warningCount", target = "warning_count")
	@Mapping(source = "validationStatus", target = "validation_status")
	@Mapping(source = "mainCount", target = "main_count")
	@Mapping(source = "sideboardCount", target = "sideboard_count")
	@Mapping(source = "maybeboardCount", target = "maybeboard_count")
	DeckSummaryDTO toDeckSummaryDTO(DeckSummary summary);

	List<DeckSummaryDTO> toDeckSummaryDTOs(List<DeckSummary> summaries);

	@Mapping(source = "cardId", target = "card_id")
	@Mapping(source = "deckId", target = "deck_id")
	@Mapping(source = "section", target = "section", qualifiedByName = "stringToSection")
	@Mapping(source = "finish", target = "finish", qualifiedByName = "finishToDto")
	@Mapping(source = "cardName", target = "card_name")
	@Mapping(source = "manaCost", target = "mana_cost")
	@Mapping(source = "typeLine", target = "type_line")
	@Mapping(source = "cardType", target = "card_type")
	@Mapping(source = "rarity", target = "rarity", qualifiedByName = "deckRarityToDto")
	@Mapping(source = "imageUrl", target = "image_url")
	@Mapping(source = "artCropUrl", target = "art_crop_url")
	@Mapping(source = "cardSetCode", target = "set_code")
	@Mapping(source = "collectorNumber", target = "collector_number")
	@Mapping(source = "copiesLimit", target = "copies_limit")
	@Mapping(source = "oracleId", target = "oracle_id")
	CardDeckDTO toCardDeckDTO(CardInDeck cardInDeck);

	@Mapping(target = "id", ignore = true)
	@Mapping(source = "card_id", target = "cardId")
	@Mapping(source = "deck_id", target = "deckId")
	@Mapping(source = "section", target = "section", qualifiedByName = "sectionToString")
	@Mapping(source = "finish", target = "finish", qualifiedByName = "finishToString")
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
	CardInDeck toCardInDeck(CardDeckDTO cardDeckDTO);

	@Named("deckRarityToDto")
	default CardDeckDTO.Rarity deckRarityToDto(String rarity) {
		if (rarity == null) {
			return null;
		}
		final String normalized = rarity.trim().toLowerCase(java.util.Locale.ROOT);
		for (final CardDeckDTO.Rarity value : CardDeckDTO.Rarity.values()) {
			if (value.getValue().equals(normalized)) {
				return value;
			}
		}
		return CardDeckDTO.Rarity.SPECIAL;
	}

	@Named("sectionToString")
	default String sectionToString(CardDeckDTO.Section section) {
		return section != null ? section.getValue() : null;
	}

	@Named("finishToDto")
	default CardDeckDTO.Finish finishToDto(String finish) {
		if (finish == null) {
			return CardDeckDTO.Finish.NONFOIL;
		}
		return switch (finish.toLowerCase(java.util.Locale.ROOT)) {
			case "foil" -> CardDeckDTO.Finish.FOIL;
			case "etched" -> CardDeckDTO.Finish.ETCHED;
			default -> CardDeckDTO.Finish.NONFOIL;
		};
	}

	@Named("finishToString")
	default String finishToString(CardDeckDTO.Finish finish) {
		return finish != null ? finish.getValue() : "nonfoil";
	}

	@Named("stringToSection")
	default CardDeckDTO.Section stringToSection(String section) {
		if (section == null) {
			return null;
		}
		return Arrays.stream(CardDeckDTO.Section.values())
			.filter(value -> value.getValue().equalsIgnoreCase(section))
			.findFirst()
			.orElseThrow(() -> new InvalidDeckCompositionException(
					"Invalid section. Must be 'main', 'sideboard', or 'maybeboard'"));
	}

	// Helper method to filter cards by section
	default List<CardDeckDTO> getCardsBySection(List<CardInDeck> cards, String section) {
		if (cards == null) {
			return List.of();
		}
		return cards.stream()
			.filter(card -> section.equals(card.getSection()))
			.map(this::toCardDeckDTO).toList();
	}
}
