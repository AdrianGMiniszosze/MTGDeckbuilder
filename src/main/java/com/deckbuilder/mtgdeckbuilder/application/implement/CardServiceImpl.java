package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.CardService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardFaceRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardLegalityRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRulingRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SqlLikePattern;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.CardEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardFaceEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardRulingEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.Card;
import com.deckbuilder.mtgdeckbuilder.model.CardFace;
import com.deckbuilder.mtgdeckbuilder.model.CardLegality;
import com.deckbuilder.mtgdeckbuilder.model.CardPrinting;
import com.deckbuilder.mtgdeckbuilder.model.CardPrintingsResult;
import com.deckbuilder.mtgdeckbuilder.model.CardRuling;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class CardServiceImpl implements CardService {
	private final CardRepository cardRepository;
	private final CardFaceRepository cardFaceRepository;
	private final SetRepository setRepository;
	private final CardLegalityRepository cardLegalityRepository;
	private final CardRulingRepository cardRulingRepository;
	private final CardEntityMapper cardEntityMapper;
	private final PaginationConfig paginationConfig;

	private PageRequest createPageRequest(int pageSize, int pageNumber) {
		pageSize = this.paginationConfig.validatePageSize(pageSize);
		pageNumber = this.paginationConfig.validatePageNumber(pageNumber);
		return PageRequest.of(pageNumber, pageSize);
	}

	@Override
	public CardSearchResult getAllCardsPage(int pageSize, int pageNumber, boolean includeObsolete) {
		log.debug("Fetching all cards with pageSize={}, pageNumber={}, includeObsolete={}", pageSize, pageNumber,
				includeObsolete);

		final PageRequest pageRequest = createPageRequest(pageSize, pageNumber);
		final Page<CardEntity> page = includeObsolete
			? this.cardRepository.findAll(pageRequest)
			: this.cardRepository.findByIsObsoleteFalse(pageRequest);
		final List<Card> cards = mapEntities(page.getContent());

		log.debug("Retrieved {} cards (total available: {})", cards.size(), page.getTotalElements());
		return CardSearchResult.of(cards, PaginationConfig.toCount(page.getTotalElements()));
	}

	@Override
	public Optional<Card> getCardById(Long id) {
		log.debug("Fetching card with id={}", id);
		final Optional<Card> result = this.cardRepository.findById(id)
			.map(entity -> mapEntities(List.of(entity)).stream().findFirst().orElse(null));
		log.debug("Card with id={} found: {}", id, result.isPresent());
		return result;
	}

	@Override
	public CardSearchResult searchCardsWithCriteria(CardSearchCriteria criteria, int pageSize, int pageNumber) {
		log.debug("Advanced search with pageSize={}, pageNumber={}", pageSize, pageNumber);

		final PageRequest pageRequest = createPageRequest(pageSize, pageNumber);
		final Page<CardEntity> page = Boolean.TRUE.equals(criteria.getUnique())
				? this.cardRepository.searchUniqueCardsWithDetailedCriteria(criteria, pageRequest)
				: this.cardRepository.searchCardsWithDetailedCriteria(criteria, pageRequest);
		final List<Card> cards = mapEntities(page.getContent());

		log.debug("Advanced criteria search found {} cards (total available: {})", cards.size(),
				page.getTotalElements());
		return CardSearchResult.of(cards, PaginationConfig.toCount(page.getTotalElements()));
	}

	@Override
	public List<Card> getRandomCards(int count, String type, String rarity, Long formatId) {
		log.debug("Getting {} random cards", count);

		final List<CardEntity> entities = this.cardRepository.findRandomCards(count, type, rarity, formatId);
		final List<Card> cards = mapEntities(entities);

		log.debug("Found {} random cards matching criteria", cards.size());
		return cards;
	}

	@Override
	public List<CardLegality> getCardLegalities(Long cardId) {
		requireCard(cardId);
		return this.cardLegalityRepository.findAllByCardIdOrdered(cardId).stream()
			.map(legality -> CardLegality.builder()
				.formatId(legality.getFormatId())
				.formatName(legality.getFormat() != null ? legality.getFormat().getName() : null)
				.status(legality.getLegalityStatus())
				.build())
			.toList();
	}

	@Override
	public List<CardRuling> getCardRulings(Long cardId) {
		final CardEntity card = requireCard(cardId);
		if (card.getOracleId() == null) {
			return List.of();
		}
		return this.cardRulingRepository
			.findByOracleIdOrderByPublishedAtDescSourceAscCommentAsc(card.getOracleId()).stream()
			.map(ruling -> CardRuling.builder()
				.oracleId(ruling.getOracleId())
				.publishedAt(ruling.getPublishedAt())
				.source(ruling.getSource())
				.comment(ruling.getComment())
				.build())
			.toList();
	}

	@Override
	public CardPrintingsResult getCardPrintings(Long cardId, int pageSize, int pageNumber, String query) {
		final CardEntity current = requireCard(cardId);
		final int validatedPageSize = this.paginationConfig.validatePageSize(pageSize);
		final int validatedPageNumber = this.paginationConfig.validatePageNumber(pageNumber);
		if (current.getOracleId() == null) {
			final Map<Long, SetEntity> setsById = loadSets(List.of(current));
			final String filter = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
			final List<CardEntity> filtered = filter.isEmpty() || matchesPrinting(current, setsById, filter)
					? List.of(current)
					: List.of();
			final long from = Math.min((long) validatedPageNumber * validatedPageSize, filtered.size());
			final long to = Math.min(from + validatedPageSize, filtered.size());
			final List<CardPrinting> items = filtered.subList(Math.toIntExact(from), Math.toIntExact(to)).stream()
				.map(card -> toCardPrinting(card, setsById, cardId))
				.toList();
			return CardPrintingsResult.of(items, filtered.size());
		}

		final String searchPattern = SqlLikePattern.contains(query);
		final Page<CardEntity> printings = this.cardRepository.findPrintingsByOracleId(current.getOracleId(), cardId,
				searchPattern == null ? "%" : searchPattern, PageRequest.of(validatedPageNumber, validatedPageSize));
		final Map<Long, SetEntity> setsById = loadSets(printings.getContent());
		final List<CardPrinting> items = printings.getContent().stream()
			.map(card -> toCardPrinting(card, setsById, cardId))
			.toList();
		return CardPrintingsResult.of(items, PaginationConfig.toCount(printings.getTotalElements()));
	}

	/** Set name, set code or collector number, case-insensitively. */
	private boolean matchesPrinting(CardEntity card, Map<Long, SetEntity> setsById, String filter) {
		final String collectorNumber = card.getCollectorNumber();
		if (collectorNumber != null && collectorNumber.toLowerCase(Locale.ROOT).contains(filter)) {
			return true;
		}
		final SetEntity set = card.getCardSetId() == null ? null : setsById.get(card.getCardSetId());
		if (set == null) {
			return false;
		}
		final String setName = set.getName();
		final String setCode = set.getCode();
		return (setName != null && setName.toLowerCase(Locale.ROOT).contains(filter))
			|| (setCode != null && setCode.toLowerCase(Locale.ROOT).contains(filter));
	}

	private CardEntity requireCard(Long cardId) {
		return this.cardRepository.findById(cardId)
			.orElseThrow(() -> new CardNotFoundException(cardId));
	}

	private CardPrinting toCardPrinting(CardEntity card, Map<Long, SetEntity> setsById, Long currentId) {
		final SetEntity set = card.getCardSetId() == null ? null : setsById.get(card.getCardSetId());
		return CardPrinting.builder()
			.id(card.getId())
			.setId(card.getCardSetId())
			.setName(set != null ? set.getName() : null)
			.setCode(set != null ? set.getCode() : null)
			.collectorNumber(card.getCollectorNumber())
			.releasedAt(set != null ? set.getReleasedAt() : null)
			.rarity(card.getRarity())
			.imageUrl(card.getImageUrl())
			.layout(card.getLayout())
			.current(card.getId().equals(currentId))
			.build();
	}

	/**
	 * Resolves parent variants and enriches the effective cards with faces and
	 * set metadata using two batch queries, never one per row.
	 */
	private List<Card> mapEntities(List<CardEntity> entities) {
		if (entities.isEmpty()) {
			return List.of();
		}

		final Map<Long, CardEntity> byId = entities.stream()
			.collect(Collectors.toMap(CardEntity::getId, entity -> entity, (first, duplicate) -> first,
					LinkedHashMap::new));
		final Set<Long> parentIds = entities.stream()
			.map(CardEntity::getParentCardId)
			.filter(Objects::nonNull)
			.filter(id -> !byId.containsKey(id))
			.collect(Collectors.toSet());
		if (!parentIds.isEmpty()) {
			this.cardRepository.findAllById(parentIds).forEach(parent -> byId.put(parent.getId(), parent));
		}

		final Map<Long, CardEntity> effective = new LinkedHashMap<>();
		for (final CardEntity entity : entities) {
			final CardEntity chosen = entity.getParentCardId() != null
				? byId.getOrDefault(entity.getParentCardId(), entity)
				: entity;
			effective.putIfAbsent(chosen.getId(), chosen);
		}
		return enrich(new ArrayList<>(effective.values()));
	}

	private List<Card> enrich(List<CardEntity> entities) {
		final List<Long> cardIds = entities.stream().map(CardEntity::getId).toList();
		final Map<Long, List<CardFace>> facesByCard = this.cardFaceRepository
			.findByCardIdInOrderByCardIdAscFaceIndexAsc(cardIds).stream()
			.collect(Collectors.groupingBy(CardFaceEntity::getCardId, LinkedHashMap::new,
					Collectors.mapping(this.cardEntityMapper::toModel, Collectors.toList())));
		final Map<Long, SetEntity> setsById = loadSets(entities);

		return entities.stream().map(entity -> {
			final Card card = this.cardEntityMapper.toModel(entity);
			card.setFaces(Objects.requireNonNullElse(facesByCard.get(entity.getId()), List.of()));
			final SetEntity set = entity.getCardSetId() == null ? null : setsById.get(entity.getCardSetId());
			if (set != null) {
				card.setCardSetName(set.getName());
				card.setCardSetCode(set.getCode());
				card.setReleasedAt(set.getReleasedAt());
			}
			return card;
		}).toList();
	}

	private Map<Long, SetEntity> loadSets(Collection<CardEntity> entities) {
		final Set<Long> setIds = entities.stream()
			.map(CardEntity::getCardSetId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		if (setIds.isEmpty()) {
			return Map.of();
		}
		return this.setRepository.findAllById(setIds).stream()
			.collect(Collectors.toMap(SetEntity::getId, set -> set, (first, duplicate) -> first));
	}
}
