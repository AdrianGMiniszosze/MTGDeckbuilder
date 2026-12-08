package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.CollectionService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepositoryCustom.CollectionQueryResult;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CollectionEntryRepositoryCustom.CollectionUpsertResult;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CollectionEntryNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CollectionQuantityLimitException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidCollectionDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.CollectionEntryEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CollectionEntryEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntryResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionListResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionSearchCriteria;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CollectionServiceImpl implements CollectionService {

	public static final int MAX_QUANTITY = 9999;
	public static final String DEFAULT_FINISH = "nonfoil";
	public static final String DEFAULT_CONDITION = "near_mint";
	public static final String DEFAULT_LANGUAGE = "en";

	private static final Set<String> FINISHES = Set.of("nonfoil", "foil", "etched");
	private static final Set<String> CONDITIONS = Set.of("mint", "near_mint", "lightly_played", "moderately_played",
			"heavily_played", "damaged");
	private static final Set<String> SORTS = Set.of("name", "set", "rarity", "quantity", "updated_at");
	private static final Set<String> DIRECTIONS = Set.of("asc", "desc");
	private static final Set<String> RARITIES = Set.of("common", "uncommon", "rare", "mythic", "special", "bonus");
	private static final Pattern LANGUAGE = Pattern.compile("^[a-z]{2,3}$");

	private final CollectionEntryRepository collectionEntryRepository;
	private final CardRepository cardRepository;
	private final SetRepository setRepository;
	private final CollectionEntryEntityMapper entityMapper;
	private final PaginationConfig paginationConfig;

	@Override
	@Transactional(readOnly = true)
	public CollectionListResult getCollection(CollectionSearchCriteria criteria, int pageSize, int pageNumber) {
		validateCriteria(criteria);

		final int size = this.paginationConfig.validatePageSize(pageSize);
		final int page = this.paginationConfig.validatePageNumber(pageNumber);
		final long offset = (long) page * size;
		final int boundedOffset = offset > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) offset;

		final CollectionQueryResult result = this.collectionEntryRepository.search(criteria, boundedOffset, size);
		final List<CollectionEntry> entries = enrich(result.entries());
		log.debug("Collection page for user {} returned {} entries", criteria.getUserId(), entries.size());
		return CollectionListResult.of(entries, result.totalEntries(), result.totalCards());
	}

	@Override
	@Transactional
	public CollectionEntryResult addEntry(Long userId, CollectionEntry entry) {
		if (entry == null || entry.getCardId() == null || entry.getQuantity() == null) {
			throw new InvalidCollectionDataException("card_id and quantity are required");
		}
		if (entry.getQuantity() < 1 || entry.getQuantity() > MAX_QUANTITY) {
			throw new InvalidCollectionDataException("quantity must be between 1 and " + MAX_QUANTITY);
		}
		final String finish = normalize(entry.getFinish(), DEFAULT_FINISH);
		final String condition = normalize(entry.getCondition(), DEFAULT_CONDITION);
		final String language = normalize(entry.getLanguage(), DEFAULT_LANGUAGE);
		validateIdentity(finish, condition, language);

		if (!this.cardRepository.existsById(entry.getCardId())) {
			throw new CardNotFoundException(entry.getCardId());
		}

		final CollectionUpsertResult upsert = this.collectionEntryRepository.upsert(userId, entry.getCardId(), finish,
				condition, language, entry.getQuantity(), MAX_QUANTITY);
		if (upsert.id() == null) {
			throw new CollectionQuantityLimitException(MAX_QUANTITY);
		}

		final CollectionEntryEntity stored = this.collectionEntryRepository.findById(upsert.id())
			.orElseThrow(() -> new CollectionEntryNotFoundException(upsert.id()));
		log.debug("Collection entry {} {} for user {}", stored.getId(), upsert.created() ? "created" : "merged",
				userId);
		return new CollectionEntryResult(enrich(stored), upsert.created());
	}

	@Override
	@Transactional
	public CollectionEntry updateQuantity(Long userId, Long entryId, Integer quantity) {
		if (quantity == null || quantity < 1 || quantity > MAX_QUANTITY) {
			throw new InvalidCollectionDataException("quantity must be between 1 and " + MAX_QUANTITY);
		}

		final CollectionEntryEntity entity = this.collectionEntryRepository.findByIdAndUserId(entryId, userId)
			.orElseThrow(() -> new CollectionEntryNotFoundException(entryId));
		entity.setQuantity(quantity);
		final CollectionEntryEntity stored = this.collectionEntryRepository.saveAndFlush(entity);
		return enrich(stored);
	}

	@Override
	@Transactional
	public void deleteEntry(Long userId, Long entryId) {
		final CollectionEntryEntity entity = this.collectionEntryRepository.findByIdAndUserId(entryId, userId)
			.orElseThrow(() -> new CollectionEntryNotFoundException(entryId));
		this.collectionEntryRepository.delete(entity);
	}

	private void validateCriteria(CollectionSearchCriteria criteria) {
		final String sort = normalize(criteria.getSort(), "name");
		if (!SORTS.contains(sort)) {
			throw new InvalidCollectionDataException("sort must be one of " + SORTS);
		}
		final String direction = normalize(criteria.getDirection(), "asc");
		if (!DIRECTIONS.contains(direction)) {
			throw new InvalidCollectionDataException("direction must be asc or desc");
		}
		if (hasText(criteria.getFinish())) {
			validateFinish(normalize(criteria.getFinish(), null));
		}
		if (hasText(criteria.getCondition())) {
			validateCondition(normalize(criteria.getCondition(), null));
		}
		if (hasText(criteria.getLanguage())) {
			validateLanguage(normalize(criteria.getLanguage(), null));
		}
		if (hasText(criteria.getRarity()) && !RARITIES.contains(normalize(criteria.getRarity(), null))) {
			throw new InvalidCollectionDataException("rarity must be one of " + RARITIES);
		}
		if (hasText(criteria.getSet()) && !this.setRepository.existsByCodeIgnoreCase(criteria.getSet().trim())) {
			throw new InvalidCollectionDataException("set must be an existing set code");
		}
		criteria.setSort(sort);
		criteria.setDirection(direction);
	}

	private void validateIdentity(String finish, String condition, String language) {
		validateFinish(finish);
		validateCondition(condition);
		validateLanguage(language);
	}

	private static void validateFinish(String finish) {
		if (!FINISHES.contains(finish)) {
			throw new InvalidCollectionDataException("finish must be one of " + FINISHES);
		}
	}

	private static void validateCondition(String condition) {
		if (!CONDITIONS.contains(condition)) {
			throw new InvalidCollectionDataException("condition must be one of " + CONDITIONS);
		}
	}

	private static void validateLanguage(String language) {
		if (!LANGUAGE.matcher(language).matches()) {
			throw new InvalidCollectionDataException("language must match ^[a-z]{2,3}$");
		}
	}

	private CollectionEntry enrich(CollectionEntryEntity entity) {
		return enrich(List.of(entity)).getFirst();
	}

	/**
	 * Resolves the card and set summary with two batch queries, never one per
	 * row, so the page size does not multiply the query count.
	 */
	private List<CollectionEntry> enrich(List<CollectionEntryEntity> entities) {
		if (entities.isEmpty()) {
			return List.of();
		}

		final Set<Long> cardIds = entities.stream()
			.map(CollectionEntryEntity::getCardId)
			.collect(Collectors.toSet());
		final Map<Long, CardEntity> cardsById = this.cardRepository.findAllById(cardIds).stream()
			.collect(Collectors.toMap(CardEntity::getId, Function.identity()));

		final Collection<CardEntity> cards = cardsById.values();
		final Set<Long> setIds = cards.stream()
			.map(CardEntity::getCardSetId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		final Map<Long, SetEntity> setsById = setIds.isEmpty()
			? Map.of()
			: this.setRepository.findAllById(setIds).stream()
				.collect(Collectors.toMap(SetEntity::getId, Function.identity()));

		return entities.stream().map(entity -> {
			final CollectionEntry entry = this.entityMapper.toModel(entity);
			final CardEntity card = cardsById.get(entity.getCardId());
			if (card != null) {
				entry.setCardName(card.getName());
				entry.setRarity(card.getRarity());
				entry.setImageUrl(card.getImageUrl());
				entry.setManaCost(card.getManaCost());
				entry.setCmc(card.getCmc());
				entry.setTypeLine(card.getTypeLine());
				entry.setCollectorNumber(card.getCollectorNumber());
				entry.setCardSetId(card.getCardSetId());
				final SetEntity set = card.getCardSetId() == null ? null : setsById.get(card.getCardSetId());
				if (set != null) {
					entry.setSetName(set.getName());
					entry.setSetCode(set.getCode());
				}
			}
			return entry;
		}).toList();
	}

	private static String normalize(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value.trim().toLowerCase(Locale.ROOT);
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
