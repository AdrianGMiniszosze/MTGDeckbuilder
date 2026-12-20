package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.CardsApi;
import com.deckbuilder.apigenerator.openapi.api.model.CardDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardLegalityDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardPrintingDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardPrintingsResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardRulingDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardTagDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardSearchResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardTagRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardTagUpdateDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PublicCanonicalCardTagDTO;
import com.deckbuilder.mtgdeckbuilder.application.CardService;
import com.deckbuilder.mtgdeckbuilder.application.CardTagService;
import com.deckbuilder.mtgdeckbuilder.application.CanonicalCardTagService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CardMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CardTagMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CanonicalCardTagMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.TextSearchTerms;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidQueryParameterException;
import com.deckbuilder.mtgdeckbuilder.model.Card;
import com.deckbuilder.mtgdeckbuilder.model.CardLegality;
import com.deckbuilder.mtgdeckbuilder.model.CardPrinting;
import com.deckbuilder.mtgdeckbuilder.model.CardPrintingsResult;
import com.deckbuilder.mtgdeckbuilder.model.CardRuling;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import com.deckbuilder.mtgdeckbuilder.model.CardTag;
import com.deckbuilder.mtgdeckbuilder.model.ColorMatchMode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Locale;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class CardController implements CardsApi {
	private final CardService cardService;
	private final CardTagService cardTagService;
	private final CanonicalCardTagService canonicalCardTagService;
	private final CardMapper cardMapper;
	private final CardTagMapper cardTagMapper;
	private final CanonicalCardTagMapper canonicalCardTagMapper;
	private final PaginationConfig paginationConfig;

	@Override
	public ResponseEntity<CardSearchResponseDTO> listCards(
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@RequestParam(name = "include_obsolete", required = false) Boolean includeObsolete) {
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int pageNumber = this.paginationConfig.validatePageNumber(pagenumber);
		final CardSearchResult result = this.cardService.getAllCardsPage(size, pageNumber,
				Boolean.TRUE.equals(includeObsolete));
		final List<CardDTO> cardDtos = result.getCards().stream().map(this.cardMapper::toDto).toList();
		return ResponseEntity.ok(CardSearchResponseDTO.builder()
			.cards(cardDtos)
			.total_count(result.getTotalCount())
			.page_info(PaginationConfig.pageInfo(pageNumber, size, result.getTotalCount()))
			.build());
	}

	@Override
	public ResponseEntity<CardDTO> getCardById(Integer id) {
		final Card card = this.cardService.getCardById(id.longValue())
				.orElseThrow(() -> new CardNotFoundException(id.longValue()));
		return ResponseEntity.ok(this.cardMapper.toDto(card));
	}

	@Override
	public ResponseEntity<List<CardLegalityDTO>> getCardLegalities(Integer id) {
		final List<CardLegalityDTO> legalities = this.cardService.getCardLegalities(id.longValue()).stream()
			.map(this::toDto)
			.toList();
		return ResponseEntity.ok(legalities);
	}

	@Override
	public ResponseEntity<List<CardRulingDTO>> getCardRulings(Integer id) {
		final List<CardRulingDTO> rulings = this.cardService.getCardRulings(id.longValue()).stream()
			.map(this::toDto)
			.toList();
		return ResponseEntity.ok(rulings);
	}

	@Override
	public ResponseEntity<CardPrintingsResponseDTO> getCardPrintings(Integer id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@RequestParam(name = "q", required = false) String q) {
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int pageNumber = this.paginationConfig.validatePageNumber(pagenumber);
		final CardPrintingsResult result = this.cardService.getCardPrintings(id.longValue(), size, pageNumber, q);
		final List<CardPrintingDTO> items = result.getItems().stream().map(this::toDto).toList();
		return ResponseEntity.ok(CardPrintingsResponseDTO.builder()
			.items(items)
			.total_count(result.getTotalCount())
			.page_info(PaginationConfig.pageInfo(pageNumber, size, result.getTotalCount()))
			.build());
	}

	private CardLegalityDTO toDto(CardLegality legality) {
		return CardLegalityDTO.builder()
			.format_id(legality.getFormatId().intValue())
			.format_name(legality.getFormatName())
			.status(toLegalityStatus(legality.getStatus()))
			.build();
	}

	private CardLegalityDTO.Status toLegalityStatus(String status) {
		return switch (status.toLowerCase(Locale.ROOT)) {
			case "legal" -> CardLegalityDTO.Status.LEGAL;
			case "not_legal" -> CardLegalityDTO.Status.NOT_LEGAL;
			case "restricted" -> CardLegalityDTO.Status.RESTRICTED;
			case "banned" -> CardLegalityDTO.Status.BANNED;
			default -> CardLegalityDTO.Status.NOT_LEGAL;
		};
	}

	private CardRulingDTO toDto(CardRuling ruling) {
		return CardRulingDTO.builder()
			.published_at(ruling.getPublishedAt())
			.source(ruling.getSource())
			.comment(ruling.getComment())
			.build();
	}

	private CardPrintingDTO toDto(CardPrinting printing) {
		return CardPrintingDTO.builder()
			.id(printing.getId().intValue())
			.set_id(printing.getSetId() != null ? printing.getSetId().intValue() : null)
			.set_name(printing.getSetName())
			.set_code(printing.getSetCode())
			.collector_number(printing.getCollectorNumber())
			.released_at(printing.getReleasedAt())
			.rarity(toRarity(printing.getRarity()))
			.image_url(printing.getImageUrl())
			.layout(printing.getLayout())
			.is_current(printing.isCurrent())
			.build();
	}

	private CardPrintingDTO.Rarity toRarity(String rarity) {
		return switch (rarity.toLowerCase(Locale.ROOT)) {
			case "common" -> CardPrintingDTO.Rarity.COMMON;
			case "uncommon" -> CardPrintingDTO.Rarity.UNCOMMON;
			case "rare" -> CardPrintingDTO.Rarity.RARE;
			case "mythic" -> CardPrintingDTO.Rarity.MYTHIC;
			case "bonus" -> CardPrintingDTO.Rarity.BONUS;
			default -> CardPrintingDTO.Rarity.SPECIAL;
		};
	}

	/**
	 * {@code colors_match} is a contract enum; an unknown value is a bad request
	 * rather than a silent fallback to {@code exact}.
	 */
	private static ColorMatchMode parseColorsMatch(String value) {
		if (value == null) {
			return ColorMatchMode.EXACT;
		}
		return switch (value.trim().toLowerCase(Locale.ROOT)) {
			case "exact" -> ColorMatchMode.EXACT;
			case "within" -> ColorMatchMode.WITHIN;
			default -> throw new InvalidQueryParameterException(
					"Invalid colors_match. Must be 'exact' or 'within'");
		};
	}

	@Override
	public ResponseEntity<List<PublicCanonicalCardTagDTO>> listTagsForCard(Integer id) {
		final var tags = this.canonicalCardTagService.findPublicTags(id.longValue());
		return ResponseEntity.ok(this.canonicalCardTagMapper.toPublicDtos(tags));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CardTagDTO> createCardTag(Integer id, @Valid CardTagRequestDTO cardTagRequestDTO) {
		final var cardTag = CardTag.builder()
			.tagId(cardTagRequestDTO.getTag_id().longValue())
			.weight(cardTagRequestDTO.getWeight() != null ? cardTagRequestDTO.getWeight().doubleValue() : null)
			.confidence(
					cardTagRequestDTO.getConfidence() != null ? cardTagRequestDTO.getConfidence().doubleValue() : null)
			.build();
		final var created = this.cardTagService.createCardTag(id.longValue(), cardTag);
		return ResponseEntity.status(HttpStatus.CREATED).body(this.cardTagMapper.toCardTagDTO(created));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<CardTagDTO> updateCardTag(Integer id, Integer tagId,
			@Valid CardTagUpdateDTO cardTagUpdateDTO) {
		final var cardTag = CardTag.builder()
			.weight(cardTagUpdateDTO.getWeight() != null ? cardTagUpdateDTO.getWeight().doubleValue() : null)
			.confidence(
					cardTagUpdateDTO.getConfidence() != null ? cardTagUpdateDTO.getConfidence().doubleValue() : null)
			.build();
		final var updated = this.cardTagService.updateCardTag(id.longValue(), tagId.longValue(), cardTag);
		return ResponseEntity.ok(this.cardTagMapper.toCardTagDTO(updated));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteCardTag(Integer id, Integer tagId) {
		this.cardTagService.deleteCardTag(id.longValue(), tagId.longValue());
		return ResponseEntity.noContent().build();
	}


	@Override
	public ResponseEntity<CardSearchResponseDTO> searchCards(
			@RequestParam(name = "name", required = false) String name,
			@RequestParam(name = "type", required = false) String type,
			@RequestParam(name = "rarity", required = false) String rarity,
			@RequestParam(name = "colors", required = false) String colors,
			@RequestParam(name = "colors_match", required = false) String colorsMatch,
			@RequestParam(name = "cmc_min", required = false) Integer cmcMin,
			@RequestParam(name = "cmc_max", required = false) Integer cmcMax,
			@RequestParam(name = "power_min", required = false) String powerMin,
			@RequestParam(name = "power_max", required = false) String powerMax,
			@RequestParam(name = "toughness_min", required = false) String toughnessMin,
			@RequestParam(name = "toughness_max", required = false) String toughnessMax,
			@RequestParam(name = "set_id", required = false) Integer setId,
			@RequestParam(name = "format_id", required = false) Integer formatId,
			@RequestParam(name = "text_contains", required = false) String textContains,
			@RequestParam(name = "keywords", required = false) String keywords,
			@RequestParam(name = "is_foil", required = false) Boolean isFoil,
			@RequestParam(name = "is_promo", required = false) Boolean isPromo,
			@RequestParam(name = "language", required = false) String language,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@RequestParam(name = "include_obsolete", required = false) Boolean includeObsolete,
			@RequestParam(name = "sort_by", required = false) String sortBy,
			@RequestParam(name = "sort_order", required = false) String sortOrder,
			@RequestParam(name = "unique", required = false) Boolean unique,
			@RequestParam(name = "commander_only", required = false) Boolean commanderOnly) {

		// Set default values
		pagesize = this.paginationConfig.validatePageSize(pagesize);
		pagenumber = this.paginationConfig.validatePageNumber(pagenumber);
		sortBy = sortBy != null ? sortBy : "name";
		sortOrder = sortOrder != null ? sortOrder : "asc";
		language = language != null ? language : "en";
		final List<String> textTerms = TextSearchTerms.parse(textContains);

		// Build search criteria object
		final CardSearchCriteria criteria = CardSearchCriteria.builder()
			.name(name)
			.type(type)
			.rarity(rarity)
			.colors(colors)
			.colorsMatch(parseColorsMatch(colorsMatch))
			.cmcMin(cmcMin)
			.cmcMax(cmcMax)
			.powerMin(powerMin)
			.powerMax(powerMax)
			.toughnessMin(toughnessMin)
			.toughnessMax(toughnessMax)
			.setId(setId != null ? setId.longValue() : null)
			.formatId(formatId != null ? formatId.longValue() : null)
			.textContains(textContains)
			.textTerms(textTerms)
			.keywords(keywords)
			.isFoil(isFoil)
			.isPromo(isPromo)
			.language(language)
			.sortBy(sortBy)
			.sortOrder(sortOrder)
			.includeObsolete(Boolean.TRUE.equals(includeObsolete))
			.unique(Boolean.TRUE.equals(unique))
			.commanderOnly(Boolean.TRUE.equals(commanderOnly))
			.build();

		// Perform search
		final CardSearchResult result = this.cardService.searchCardsWithCriteria(criteria, pagesize, pagenumber);

		// Convert to DTOs
		final List<CardDTO> cardDTOs = result.getCards().stream()
			.map(this.cardMapper::toDto)
			.toList();

		// Create page info using the shared helper
		final PageInfoDTO pageInfo = PaginationConfig.pageInfo(pagenumber, pagesize, result.getTotalCount());

		// Create response
		final CardSearchResponseDTO response = CardSearchResponseDTO.builder()
			.page_info(pageInfo)
			.total_count(result.getTotalCount())
			.cards(cardDTOs)
			.build();

		return ResponseEntity.ok(response);
	}

	@Override
    public ResponseEntity<List<CardDTO>> getRandomCards(
			@RequestParam(name = "count", required = false) Integer count,
			@RequestParam(name = "type", required = false) String type,
			@RequestParam(name = "rarity", required = false) String rarity,
			@RequestParam(name = "format_id", required = false) Integer formatId) {

		count = count != null ? count : 1;
		if (count < 1 || count > 50) {
			throw new InvalidQueryParameterException("count must be between 1 and 50");
		}

		final List<Card> randomCards = this.cardService.getRandomCards(count, type, rarity,
			formatId != null ? formatId.longValue() : null);

		final List<CardDTO> cardDTOs = randomCards.stream()
			.map(this.cardMapper::toDto)
			.toList();

		return ResponseEntity.ok(cardDTOs);
	}

}
