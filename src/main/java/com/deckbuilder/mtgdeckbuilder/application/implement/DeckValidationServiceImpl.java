package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.CompanionRules;
import com.deckbuilder.mtgdeckbuilder.application.CommanderRules;
import com.deckbuilder.mtgdeckbuilder.application.DeckValidationService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardLegalityRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Evaluates deck composition and reports every problem it finds instead of
 * throwing on the first one.
 *
 * <p>
 * Copy limits are counted by {@code oracle_id}: a card is the same card across
 * printings, so four copies of two printings are eight copies. Basic lands are
 * exempt and {@code cards.copies_limit} wins over the format (0 = any number,
 * N = exact cap). {@code maybeboard} is ignored for both counts and sizes.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DeckValidationServiceImpl implements DeckValidationService {

	private static final String MAIN = "main";
	private static final String SIDEBOARD = "sideboard";
	private static final String MAYBEBOARD = "maybeboard";
	private static final Set<String> COUNTED_SECTIONS = Set.of(MAIN, SIDEBOARD);

	private final DeckRepository deckRepository;
	private final CardRepository cardRepository;
	private final FormatRepository formatRepository;
	private final CardLegalityRepository cardLegalityRepository;
	private final CardInDeckRepository cardInDeckRepository;
	private final DeckCommanderRepository deckCommanderRepository;

	@Override
	@Transactional(readOnly = true)
	public DeckValidationResult evaluate(Long deckId) {
		log.debug("Evaluating deck {}", deckId);

		final DeckEntity deck = this.deckRepository.findById(deckId)
			.orElseThrow(() -> new DeckNotFoundException(deckId));
		final List<CardInDeckEntity> entries = this.cardInDeckRepository.findByDeckId(deckId);
		final Map<Long, CardEntity> cardsById = this.cardsById(entries);
		return this.evaluate(deck, entries, cardsById, null);
	}

	@Override
	@Transactional(readOnly = true)
	public DeckValidationResult evaluate(DeckEntity deck, List<CardInDeckEntity> entries,
			Map<Long, CardEntity> cardsById, List<Long> commanderCardIds) {
		final Long formatId = deck.getFormatId();
		if (formatId == null) {
			throw new InvalidDeckCompositionException("Deck format is not specified");
		}
		final FormatEntity format = this.formatRepository.findById(formatId)
			.orElseThrow(() -> new FormatNotFoundException(formatId));

		final List<Long> commanders = commanderCardIds != null ? commanderCardIds
				: (format.isRequiresCommander() ? this.commanderCardIds(deck.getId()) : List.of());
		final CardEntity companion = deck.getCompanionCardId() == null ? null
				: this.cardRepository.findById(deck.getCompanionCardId()).orElse(null);
		final Set<Long> legalityCardIds = new HashSet<>(cardsById.keySet());
		if (companion != null) {
			legalityCardIds.add(companion.getId());
		}
		final Map<Long, String> legality = format.isTracksLegality()
				? this.legalityByCardId(format.getId(), legalityCardIds)
				: Map.of();
		return this.evaluateWithContext(deck, entries, cardsById, commanders, format, legality, companion);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, DeckValidationResult> evaluateAll(List<DeckEntity> decks) {
		if (decks == null || decks.isEmpty()) {
			return Map.of();
		}

		final Set<Long> formatIds = new LinkedHashSet<>();
		for (final DeckEntity deck : decks) {
			if (deck.getFormatId() == null) {
				throw new InvalidDeckCompositionException("Deck format is not specified");
			}
			formatIds.add(deck.getFormatId());
		}
		final Map<Long, FormatEntity> formatsById = this.formatRepository.findAllById(formatIds)
			.stream()
			.collect(Collectors.toMap(FormatEntity::getId, format -> format, (first, second) -> first));
		for (final DeckEntity deck : decks) {
			if (!formatsById.containsKey(deck.getFormatId())) {
				throw new FormatNotFoundException(deck.getFormatId());
			}
		}

		final List<Long> deckIds = decks.stream().map(DeckEntity::getId).toList();
		final List<CardInDeckEntity> allEntries = this.cardInDeckRepository.findByDeckIdIn(deckIds);
		final Map<Long, List<CardInDeckEntity>> entriesByDeck = allEntries.stream()
			.collect(Collectors.groupingBy(CardInDeckEntity::getDeckId));
		final Map<Long, CardEntity> cardsById = this.cardsById(allEntries);

		final boolean needsCommanders = formatsById.values().stream().anyMatch(FormatEntity::isRequiresCommander);
		final Map<Long, List<Long>> commandersByDeck = needsCommanders
				? this.deckCommanderRepository.findByDeckIdIn(deckIds)
					.stream()
					.collect(Collectors.groupingBy(DeckCommanderEntity::getDeckId,
							Collectors.mapping(DeckCommanderEntity::getCardId,
									Collectors.collectingAndThen(Collectors.toList(),
											ids -> ids.stream().sorted().toList()))))
				: Map.of();

		final Set<Long> companionIds = decks.stream()
			.map(DeckEntity::getCompanionCardId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		final Map<Long, CardEntity> companionsById = companionIds.isEmpty() ? Map.of()
				: this.cardRepository.findAllById(companionIds)
					.stream()
					.collect(Collectors.toMap(CardEntity::getId, card -> card, (first, second) -> first));

		final Map<Long, List<Long>> deckIdsByFormat = decks.stream()
			.collect(Collectors.groupingBy(DeckEntity::getFormatId,
					Collectors.mapping(DeckEntity::getId, Collectors.toList())));
		final Map<Long, Map<Long, String>> legalityByFormat = new LinkedHashMap<>();
		for (final Map.Entry<Long, List<Long>> entry : deckIdsByFormat.entrySet()) {
			final FormatEntity format = formatsById.get(entry.getKey());
			if (!format.isTracksLegality()) {
				continue;
			}
			final Set<Long> deckIdsForFormat = Set.copyOf(entry.getValue());
			final Set<Long> cardIds = allEntries.stream()
				.filter(row -> deckIdsForFormat.contains(row.getDeckId()))
				.map(CardInDeckEntity::getCardId)
				.collect(Collectors.toCollection(HashSet::new));
			decks.stream()
				.filter(deck -> deck.getFormatId().equals(format.getId()))
				.map(DeckEntity::getCompanionCardId)
				.filter(Objects::nonNull)
				.forEach(cardIds::add);
			legalityByFormat.put(format.getId(), this.legalityByCardId(format.getId(), cardIds));
		}

		final Map<Long, DeckValidationResult> results = new LinkedHashMap<>();
		for (final DeckEntity deck : decks) {
			final FormatEntity format = formatsById.get(deck.getFormatId());
			final List<CardInDeckEntity> entries = entriesByDeck.getOrDefault(deck.getId(), List.of());
			final List<Long> commanders = commandersByDeck.getOrDefault(deck.getId(), List.of());
			final Map<Long, String> legality = legalityByFormat.getOrDefault(format.getId(), Map.of());
			final CardEntity companion = deck.getCompanionCardId() == null ? null
					: companionsById.get(deck.getCompanionCardId());
			results.put(deck.getId(), this.evaluateWithContext(deck, entries, cardsById, commanders, format, legality,
					companion));
		}
		return results;
	}

	private DeckValidationResult evaluateWithContext(DeckEntity deck, List<CardInDeckEntity> entries,
			Map<Long, CardEntity> cardsById, List<Long> commanders, FormatEntity format,
			Map<Long, String> legality, CardEntity companion) {
		final List<DeckIssue> issues = new ArrayList<>();

		this.checkCopyLimits(entries, cardsById, format, legality, issues);
		if (format.isTracksLegality()) {
			this.checkLegality(entries, cardsById, format, Set.copyOf(commanders), legality, issues);
		}
		this.checkSectionSizes(entries, format, issues);
		if (format.isRequiresCommander()) {
			this.checkCommanderRules(entries, cardsById, commanders, issues);
		}
		if (deck.getCompanionCardId() != null) {
			this.checkCompanionRules(deck, companion, entries, cardsById, commanders, format, legality, issues);
		}

		return this.buildResult(deck, issues);
	}

	// ---------------------------------------------------------------------
	// Copy limits
	// ---------------------------------------------------------------------

	@Override
	public Optional<CopyLimitViolation> checkCopyLimit(DeckEntity deck, List<CardInDeckEntity> entries, Long cardId,
			String section) {
		if (cardId == null || !COUNTED_SECTIONS.contains(section)) {
			return Optional.empty();
		}
		return this.checkCopyLimits(deck, entries, Set.of(cardId));
	}

	@Override
	public Optional<CopyLimitViolation> checkCopyLimits(DeckEntity deck, List<CardInDeckEntity> entries,
			Set<Long> affectedCardIds) {
		if (deck.getFormatId() == null) {
			return Optional.empty();
		}
		final FormatEntity format = this.formatRepository.findById(deck.getFormatId())
			.orElseThrow(() -> new FormatNotFoundException(deck.getFormatId()));
		if (entries.isEmpty() || affectedCardIds.isEmpty()) {
			return Optional.empty();
		}
		final Set<Long> cardIds = entries.stream()
			.filter(entry -> COUNTED_SECTIONS.contains(entry.getSection()))
			.map(CardInDeckEntity::getCardId)
			.collect(Collectors.toCollection(LinkedHashSet::new));
		cardIds.addAll(affectedCardIds);
		final Map<Long, CardEntity> cardsById = this.cardRepository.findAllById(cardIds)
			.stream()
			.collect(Collectors.toMap(CardEntity::getId, card -> card, (first, second) -> first));
		final Map<String, List<CardInDeckEntity>> groups = new LinkedHashMap<>();
		for (final CardInDeckEntity entry : entries) {
			if (!COUNTED_SECTIONS.contains(entry.getSection())) {
				continue;
			}
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card != null) {
				groups.computeIfAbsent(this.cardIdentity(card), key -> new ArrayList<>()).add(entry);
			}
		}
		final List<List<CardInDeckEntity>> affectedGroups = groups.values().stream()
			.filter(group -> group.stream().anyMatch(entry -> affectedCardIds.contains(entry.getCardId())))
			.toList();
		final Set<Long> affectedGroupCardIds = affectedGroups.stream()
			.flatMap(List::stream)
			.map(CardInDeckEntity::getCardId)
			.collect(Collectors.toSet());
		final Map<Long, String> legality = format.isTracksLegality()
				? this.legalityByCardId(format.getId(), affectedGroupCardIds)
				: Map.of();
		for (final List<CardInDeckEntity> group : affectedGroups) {
			final CardInDeckEntity affected = group.stream()
				.filter(entry -> affectedCardIds.contains(entry.getCardId()))
				.findFirst()
				.orElseThrow();
			final long total = group.stream().mapToLong(CardInDeckEntity::getQuantity).sum();
			final CopyLimit limit = this.resolveCopyLimit(group, cardsById, format, legality);
			if (limit.unlimited() || total <= limit.max()) {
				continue;
			}
			final CardEntity affectedCard = cardsById.get(affected.getCardId());
			final String name = affectedCard.getName() != null
					? affectedCard.getName()
					: "card " + affectedCard.getId();
			return Optional.of(new CopyLimitViolation(name, (int) Math.min(total, Integer.MAX_VALUE),
					limit.max(), affectedCard.getId()));
		}
		return Optional.empty();
	}

	private void checkCopyLimits(List<CardInDeckEntity> entries, Map<Long, CardEntity> cardsById,
			FormatEntity format, Map<Long, String> legality, List<DeckIssue> issues) {
		final Map<String, List<CardInDeckEntity>> byCardIdentity = new LinkedHashMap<>();
		for (final CardInDeckEntity entry : entries) {
			if (!COUNTED_SECTIONS.contains(entry.getSection())) {
				continue;
			}
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}
			byCardIdentity.computeIfAbsent(this.cardIdentity(card), key -> new ArrayList<>()).add(entry);
		}
		if (byCardIdentity.isEmpty()) {
			return;
		}

		for (final List<CardInDeckEntity> group : byCardIdentity.values()) {
			final long total = group.stream().mapToLong(CardInDeckEntity::getQuantity).sum();
			final CopyLimit limit = this.resolveCopyLimit(group, cardsById, format, legality);
			if (limit.unlimited() || total <= limit.max()) {
				continue;
			}

			final CardInDeckEntity reference = group.get(0);
			final CardEntity card = cardsById.get(reference.getCardId());
			final boolean singleSection = group.stream().map(CardInDeckEntity::getSection).distinct().count() == 1;

			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(limit.exceededCode())
				.message(String.format("%s: %d copies exceed the limit of %d for this format.", card.getName(), total,
						limit.max()))
				.cardId(card.getId())
				.deckContentId(group.size() == 1 ? reference.getId() : null)
				.section(singleSection ? reference.getSection() : null)
				.build());
		}
	}

	private CopyLimit resolveCopyLimit(List<CardInDeckEntity> group, Map<Long, CardEntity> cardsById,
			FormatEntity format, Map<Long, String> legality) {
		final List<CardEntity> cards = group.stream()
			.map(entry -> cardsById.get(entry.getCardId()))
			.filter(Objects::nonNull)
			.toList();

		// Card text wins over the format: "any number of cards named X" (0) or
		// "up to N cards named X" (N).
		final List<Integer> explicitLimits = cards.stream()
			.map(CardEntity::getCopiesLimit)
			.filter(Objects::nonNull)
			.toList();
		if (explicitLimits.contains(0)) {
			return CopyLimit.noLimit();
		}
		if (!explicitLimits.isEmpty()) {
			return new CopyLimit(explicitLimits.stream().min(Integer::compare).orElseThrow(), false,
					DeckIssueCode.MAX_COPIES_EXCEEDED);
		}

		if (cards.stream().anyMatch(card -> Boolean.TRUE.equals(card.getIsBasicLand()))) {
			return CopyLimit.noLimit();
		}

		if (group.stream().anyMatch(entry -> "restricted".equals(legality.get(entry.getCardId())))) {
			return new CopyLimit(1, false, DeckIssueCode.MAX_COPIES_EXCEEDED);
		}

		if (format.isSingleton()) {
			return new CopyLimit(1, false, DeckIssueCode.SINGLETON_VIOLATION);
		}

		return new CopyLimit(format.getMaxCopies(), false, DeckIssueCode.MAX_COPIES_EXCEEDED);
	}

	/**
	 * Identity used to group copies: the oracle id when the import provided it,
	 * the printing otherwise. Grouping by null oracle ids would merge unrelated
	 * cards.
	 */
	private String cardIdentity(CardEntity card) {
		return card.getOracleId() != null ? "oracle:" + card.getOracleId() : "card:" + card.getId();
	}

	// ---------------------------------------------------------------------
	// Legality
	// ---------------------------------------------------------------------

	private void checkLegality(List<CardInDeckEntity> entries, Map<Long, CardEntity> cardsById, FormatEntity format,
			Set<Long> commanderIds, Map<Long, String> legality, List<DeckIssue> issues) {
		for (final CardInDeckEntity entry : entries) {
			if (MAYBEBOARD.equals(entry.getSection())) {
				continue;
			}
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}

			final boolean commander = commanderIds.contains(entry.getCardId());
			final String status = legality.get(entry.getCardId());
			if (status == null) {
				issues.add(this.cardIssue(IssueSeverity.WARNING, DeckIssueCode.LEGALITY_UNKNOWN, card, entry,
						String.format("%s has no legality data for this format; treated as unknown.", card.getName())));
			} else if ("banned".equals(status)) {
				issues.add(this.cardIssue(IssueSeverity.ERROR,
						commander ? DeckIssueCode.COMMANDER_NOT_LEGAL : DeckIssueCode.CARD_BANNED, card, entry,
						String.format(commander ? "%s is banned in this format and cannot be the commander."
								: "%s is banned in this format.", card.getName())));
			} else if ("not_legal".equals(status)) {
				issues.add(this.cardIssue(IssueSeverity.ERROR,
						commander ? DeckIssueCode.COMMANDER_NOT_LEGAL : DeckIssueCode.CARD_NOT_LEGAL, card, entry,
						String.format(commander ? "%s is not legal in this format and cannot be the commander."
								: "%s is not legal in this format.", card.getName())));
			}
		}
	}

	private Map<Long, String> legalityByCardId(Long formatId, Collection<Long> cardIds) {
		if (cardIds.isEmpty()) {
			return Map.of();
		}
		return this.cardLegalityRepository.findByFormatIdAndCardIdIn(formatId, cardIds)
			.stream()
			.collect(Collectors.toMap(CardLegalityEntity::getCardId, CardLegalityEntity::getLegalityStatus,
					(first, second) -> first));
	}

	// ---------------------------------------------------------------------
	// Section sizes
	// ---------------------------------------------------------------------

	private void checkSectionSizes(List<CardInDeckEntity> entries, FormatEntity format, List<DeckIssue> issues) {
		final long mainSize = this.sectionSize(entries, MAIN);
		final Integer maxDeckSize = format.getMaxDeckSize();
		if (maxDeckSize != null && mainSize > maxDeckSize) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.DECK_TOO_LARGE)
				.message(String.format("Main deck has %d cards; the format allows at most %d.", mainSize, maxDeckSize))
				.section(MAIN)
				.build());
		}
		if (mainSize < format.getMinDeckSize()) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.DECK_TOO_SMALL)
				.message(String.format("Main deck has %d cards; the format requires at least %d.", mainSize,
						format.getMinDeckSize()))
				.section(MAIN)
				.build());
		}

		final long sideboardSize = this.sectionSize(entries, SIDEBOARD);
		final Integer maxSideboardSize = format.getMaxSideboardSize();
		if (maxSideboardSize != null && sideboardSize > maxSideboardSize) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.SIDEBOARD_TOO_LARGE)
				.message(String.format("Sideboard has %d cards; the format allows at most %d.", sideboardSize,
						maxSideboardSize))
				.section(SIDEBOARD)
				.build());
		}
	}

	private long sectionSize(List<CardInDeckEntity> entries, String section) {
		return entries.stream()
			.filter(entry -> section.equals(entry.getSection()))
			.mapToLong(CardInDeckEntity::getQuantity)
			.sum();
	}

	// ---------------------------------------------------------------------
	// Companion rules
	// ---------------------------------------------------------------------

	private void checkCompanionRules(DeckEntity deck, CardEntity companion, List<CardInDeckEntity> entries,
			Map<Long, CardEntity> cardsById, List<Long> commanderIds, FormatEntity format, Map<Long, String> legality,
			List<DeckIssue> issues) {
		if (companion == null) {
			log.warn("Deck {} references companion card {} which does not exist", deck.getId(),
					deck.getCompanionCardId());
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.COMPANION_RULE_VIOLATION)
				.message(String.format("Companion card %d does not exist; remove the companion.",
						deck.getCompanionCardId()))
				.cardId(deck.getCompanionCardId())
				.build());
			return;
		}
		final String companionDisplay = companion.getName() != null ? companion.getName() : "card " + companion.getId();
		final String companionViolation = CompanionRules.validateCompanionCard(companion);
		if (companionViolation != null) {
			issues.add(this.companionIssue(companion, companionViolation));
		}

		if (format.isTracksLegality()) {
			final String status = legality.get(companion.getId());
			if (status == null) {
				issues.add(DeckIssue.builder()
					.severity(IssueSeverity.WARNING)
					.code(DeckIssueCode.LEGALITY_UNKNOWN)
					.message(String.format("%s has no legality data for this format; treated as unknown.",
							companionDisplay))
					.cardId(companion.getId())
					.build());
			} else if ("banned".equals(status)) {
				issues.add(this.companionIssue(companion,
						String.format("%s is banned in this format and cannot be a companion.", companionDisplay)));
			} else if ("not_legal".equals(status)) {
				issues.add(this.companionIssue(companion, String.format(
						"%s is not legal in this format and cannot be a companion.", companionDisplay)));
			}
		}
		final String companionName = companion.getName();
		final String normalizedName = companionName != null ? companionName.toLowerCase(Locale.ROOT) : "";
		if (format.isRequiresCommander() && normalizedName.contains("lutri")) {
			issues.add(this.companionIssue(companion,
					String.format("%s is banned in Commander and cannot be a companion.", companionDisplay)));
		}

		final String companionIdentity = this.cardIdentity(companion);
		for (final CardInDeckEntity entry : entries) {
			if (!COUNTED_SECTIONS.contains(entry.getSection())) {
				continue;
			}
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}
			if (companionIdentity.equals(this.cardIdentity(card))) {
				issues.add(this.cardIssue(IssueSeverity.ERROR, DeckIssueCode.COMPANION_RULE_VIOLATION, card, entry,
						String.format("%s cannot be both the companion and a card in the deck.", companionDisplay)));
				break;
			}
		}

		if (format.isRequiresCommander() && !commanderIds.isEmpty()) {
			final List<CardEntity> commanderCards = commanderIds.stream()
				.map(cardsById::get)
				.filter(Objects::nonNull)
				.toList();
			if (!commanderCards.isEmpty()) {
				final Set<String> commanderIdentity = commanderCards.stream()
					.flatMap(commander -> CommanderRules.colorIdentity(commander).stream())
					.collect(Collectors.toCollection(TreeSet::new));
				final Set<String> companionIdentityColors = CommanderRules.colorIdentity(companion);
				if (!commanderIdentity.containsAll(companionIdentityColors)) {
					issues.add(this.companionIssue(companion, String.format(
							"%s has companion color identity %s, outside the commander identity %s.", companionDisplay,
							String.join(",", companionIdentityColors), String.join(",", commanderIdentity))));
				}
			}
		}

		final List<CardInDeckEntity> mainEntries = entries.stream()
			.filter(entry -> MAIN.equals(entry.getSection()))
			.toList();
		for (final CardInDeckEntity entry : mainEntries) {
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}
			final String violation = CompanionRules.validateByCompanionName(companionName, card);
			if (violation != null) {
				issues.add(this.cardIssue(IssueSeverity.ERROR, DeckIssueCode.COMPANION_RULE_VIOLATION, card, entry,
						violation));
			}
		}

		if (normalizedName.contains("umori")) {
			this.checkUmori(mainEntries, cardsById, issues);
		}
		if (normalizedName.contains("yorion")) {
			this.checkYorion(entries, format, issues);
		}
		if (normalizedName.contains("zirda")) {
			this.checkZirda(mainEntries, cardsById, issues);
		}
		if (normalizedName.contains("lutri")) {
			this.checkLutri(mainEntries, cardsById, issues);
		}
	}

	private DeckIssue companionIssue(CardEntity companion, String message) {
		return DeckIssue.builder()
			.severity(IssueSeverity.ERROR)
			.code(DeckIssueCode.COMPANION_RULE_VIOLATION)
			.message(message)
			.cardId(companion.getId())
			.build();
	}

	private void checkUmori(List<CardInDeckEntity> mainEntries, Map<Long, CardEntity> cardsById,
			List<DeckIssue> issues) {
		final List<Set<String>> typeSets = new ArrayList<>();
		final Set<String> found = new TreeSet<>();
		for (final CardInDeckEntity entry : mainEntries) {
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}
			final Set<String> types = cardTypes(card);
			if (types.isEmpty() || types.contains("Land")) {
				continue;
			}
			typeSets.add(types);
			found.addAll(types);
		}
		if (typeSets.size() < 2) {
			return;
		}

		final Set<String> shared = new HashSet<>(typeSets.getFirst());
		for (int index = 1; index < typeSets.size() && !shared.isEmpty(); index++) {
			shared.retainAll(typeSets.get(index));
		}
		if (!shared.isEmpty()) {
			return;
		}

		issues.add(DeckIssue.builder()
			.severity(IssueSeverity.ERROR)
			.code(DeckIssueCode.COMPANION_RULE_VIOLATION)
			.message(String.format(
					"Companion Umori: all nonland cards must share a card type, found %s.", found))
			.section(MAIN)
			.build());
	}

	/** Individual card types; {@code card_type} is the space-joined type line. */
	private static Set<String> cardTypes(CardEntity card) {
		final String cardType = card.getCardType();
		if (cardType == null || cardType.isBlank() || "Unknown".equalsIgnoreCase(cardType)) {
			return Set.of();
		}
		return Arrays.stream(cardType.trim().split("\\s+"))
			.filter(token -> !token.isBlank())
			.collect(Collectors.toSet());
	}

	private void checkYorion(List<CardInDeckEntity> entries, FormatEntity format, List<DeckIssue> issues) {
		final int required = format.getMinDeckSize() + 20;
		final Integer maxDeckSize = format.getMaxDeckSize();
		if (maxDeckSize != null && maxDeckSize < required) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.COMPANION_RULE_VIOLATION)
				.message(String.format(
						"Companion Yorion: the format allows at most %d main-deck cards, fewer than the %d required (%d + 20).",
						maxDeckSize, required, format.getMinDeckSize()))
				.section(MAIN)
				.build());
			return;
		}
		final long mainSize = this.sectionSize(entries, MAIN);
		if (mainSize < required) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.COMPANION_RULE_VIOLATION)
				.message(String.format("Companion Yorion: main deck must have at least %d cards (%d + 20).", required,
						format.getMinDeckSize()))
				.section(MAIN)
				.build());
		}
	}

	private void checkLutri(List<CardInDeckEntity> mainEntries, Map<Long, CardEntity> cardsById,
			List<DeckIssue> issues) {
		final Set<String> seenNames = new HashSet<>();
		for (final CardInDeckEntity entry : mainEntries) {
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}
			final String cardType = card.getCardType();
			if (cardType == null || !(cardType.contains("Instant") || cardType.contains("Sorcery"))) {
				continue;
			}
			final String name = card.getName();
			if (name == null || name.isBlank()) {
				continue;
			}
			final String normalizedName = name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
			if (entry.getQuantity() > 1 || !seenNames.add(normalizedName)) {
				issues.add(this.cardIssue(IssueSeverity.ERROR, DeckIssueCode.COMPANION_RULE_VIOLATION, card, entry,
						String.format(
								"Companion Lutri: each instant and sorcery card in the main deck must have a different name; found duplicate %s.",
								name)));
				return;
			}
		}
	}

	private void checkZirda(List<CardInDeckEntity> mainEntries, Map<Long, CardEntity> cardsById,
			List<DeckIssue> issues) {
		for (final CardInDeckEntity entry : mainEntries) {
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card != null && CompanionRules.isPermanent(card) && !this.hasActivatedAbility(card)) {
				issues.add(this.cardIssue(IssueSeverity.ERROR, DeckIssueCode.COMPANION_RULE_VIOLATION, card, entry,
						"Companion Zirda: each permanent card in the main deck must have an activated ability."));
			}
		}
	}

	// ---------------------------------------------------------------------
	// Commander rules
	// ---------------------------------------------------------------------

	/**
	 * Commander rows of a deck, ordered by card id so diagnostics and responses
	 * are deterministic.
	 */
	private List<Long> commanderCardIds(Long deckId) {
		return this.deckCommanderRepository.findByDeckId(deckId)
			.stream()
			.map(DeckCommanderEntity::getCardId)
			.sorted()
			.toList();
	}

	/**
	 * A commander is a card of the deck: it must exist in {@code main} and, when
	 * the format asks for one, the deck must declare it. Pairs are checked
	 * against the partner variants and colors must fit the commanders' identity.
	 */
	private void checkCommanderRules(List<CardInDeckEntity> entries, Map<Long, CardEntity> cardsById,
			List<Long> commanderCardIds, List<DeckIssue> issues) {
		if (commanderCardIds.isEmpty()) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.MISSING_COMMANDER)
				.message("Commander format: the deck must declare at least one commander.")
				.build());
			return;
		}
		if (commanderCardIds.size() > 2) {
			issues.add(DeckIssue.builder()
				.severity(IssueSeverity.ERROR)
				.code(DeckIssueCode.TOO_MANY_COMMANDERS)
				.message(String.format("A deck can declare at most two commanders; found %d.", commanderCardIds.size()))
				.build());
			return;
		}

		final Map<Long, CardInDeckEntity> mainEntries = new LinkedHashMap<>();
		for (final CardInDeckEntity entry : entries) {
			if (MAIN.equals(entry.getSection())) {
				mainEntries.putIfAbsent(entry.getCardId(), entry);
			}
		}

		final List<CardEntity> commanders = new ArrayList<>();
		for (final Long commanderId : commanderCardIds) {
			final CardEntity card = cardsById.get(commanderId);
			final CardInDeckEntity entry = mainEntries.get(commanderId);
			if (card == null || entry == null) {
				issues.add(DeckIssue.builder()
					.severity(IssueSeverity.ERROR)
					.code(DeckIssueCode.INVALID_COMMANDER)
					.message(card == null ? String.format("Commander card %d does not exist in this deck.", commanderId)
							: String.format("%s must be in the main deck to be the commander.", card.getName()))
					.cardId(commanderId)
					.deckContentId(entry != null ? entry.getId() : null)
					.section(MAIN)
					.build());
				continue;
			}
			commanders.add(card);
		}

		if (commanders.size() == 1) {
			final CardEntity commander = commanders.getFirst();
			this.reportViolation(DeckIssueCode.INVALID_COMMANDER, commander, mainEntries.get(commander.getId()),
					CommanderRules.validateAlone(commander), issues);
		} else if (commanders.size() == 2) {
			final CardEntity first = commanders.get(0);
			final CardEntity second = commanders.get(1);
			final String pairViolation = CommanderRules.validatePair(first, second);
			if (pairViolation != null) {
				issues.add(DeckIssue.builder()
					.severity(IssueSeverity.ERROR)
					.code(DeckIssueCode.INVALID_COMMANDER_PAIR)
					.message(pairViolation)
					.cardId(first.getId())
					.deckContentId(mainEntries.get(first.getId()).getId())
					.section(MAIN)
					.build());
			} else {
				for (final CardEntity commander : commanders) {
					if (CommanderRules.isCommanderOnItsOwn(commander) || CommanderRules.isBackground(commander)) {
						continue;
					}
					this.reportViolation(DeckIssueCode.INVALID_COMMANDER, commander,
							mainEntries.get(commander.getId()), CommanderRules.validateAlone(commander), issues);
				}
			}
		}

		if (!commanders.isEmpty()) {
			this.checkColorIdentity(entries, cardsById, commanders, issues);
		}
	}

	/**
	 * Every card in main or sideboard must fit the union of the commanders'
	 * color identity; {@code maybeboard} is not part of the playable deck.
	 */
	private void checkColorIdentity(List<CardInDeckEntity> entries, Map<Long, CardEntity> cardsById,
			List<CardEntity> commanders, List<DeckIssue> issues) {
		final Set<String> commanderIdentity = commanders.stream()
			.flatMap(commander -> CommanderRules.colorIdentity(commander).stream())
			.collect(Collectors.toCollection(TreeSet::new));

		for (final CardInDeckEntity entry : entries) {
			if (!COUNTED_SECTIONS.contains(entry.getSection())) {
				continue;
			}
			final CardEntity card = cardsById.get(entry.getCardId());
			if (card == null) {
				continue;
			}
			final Set<String> identity = CommanderRules.colorIdentity(card);
			if (commanderIdentity.containsAll(identity)) {
				continue;
			}
			issues.add(this.cardIssue(IssueSeverity.ERROR, DeckIssueCode.COLOR_IDENTITY_VIOLATION, card, entry,
					String.format("%s has color identity %s, outside the commander identity %s.", card.getName(),
							String.join(",", identity), String.join(",", commanderIdentity))));
		}
	}

	private void reportViolation(DeckIssueCode code, CardEntity card, CardInDeckEntity entry, String message,
			List<DeckIssue> issues) {
		if (message != null) {
			issues.add(this.cardIssue(IssueSeverity.ERROR, code, card, entry, message));
		}
	}

	// ---------------------------------------------------------------------
	// Result
	// ---------------------------------------------------------------------

	private DeckValidationResult buildResult(DeckEntity deck, List<DeckIssue> issues) {
		final boolean hasError = issues.stream().anyMatch(issue -> issue.getSeverity() == IssueSeverity.ERROR);
		final boolean hasUnknownLegality = issues.stream()
			.anyMatch(issue -> issue.getCode() == DeckIssueCode.LEGALITY_UNKNOWN);

		final ValidationStatus validationStatus = hasError ? ValidationStatus.ILLEGAL
				: hasUnknownLegality ? ValidationStatus.UNKNOWN : ValidationStatus.LEGAL;

		return DeckValidationResult.builder()
			.deckId(deck.getId())
			.status(DeckStatus.fromValue(deck.getStatus()))
			.validationStatus(validationStatus)
			.issues(List.copyOf(issues))
			.build();
	}

	private DeckIssue cardIssue(IssueSeverity severity, DeckIssueCode code, CardEntity card, CardInDeckEntity entry,
			String message) {
		return DeckIssue.builder()
			.severity(severity)
			.code(code)
			.message(message)
			.cardId(card.getId())
			.deckContentId(entry.getId())
			.section(entry.getSection())
			.build();
	}

	// ---------------------------------------------------------------------
	// Helpers kept for callers that only need a single answer
	// ---------------------------------------------------------------------

	private Map<Long, CardEntity> cardsById(List<CardInDeckEntity> entries) {
		final Set<Long> cardIds = entries.stream().map(CardInDeckEntity::getCardId).collect(Collectors.toSet());
		if (cardIds.isEmpty()) {
			return Map.of();
		}
		return this.cardRepository.findAllById(cardIds)
			.stream()
			.collect(Collectors.toMap(CardEntity::getId, card -> card));
	}

	// ---------------------------------------------------------------------
	// Zirda heuristics
	// ---------------------------------------------------------------------

	/**
	 * Heuristic to detect an activated ability: looks for a colon with a cost-like
	 * left side.
	 */
	private boolean hasActivatedAbility(CardEntity card) {
		final String text = card.getCardText();
		if (text == null) {
			return false;
		}
		final String normalized = text.toLowerCase().replace("\n", " ");
		if (!normalized.contains(":")) {
			return false;
		}
		for (final String clause : normalized.split("\\.")) {
			final String trimmed = clause.trim();
			final int idx = trimmed.indexOf(":");
			if (idx <= 0) {
				continue;
			}
			final String left = trimmed.substring(0, idx).trim();
			if (left.contains("{") || left.contains("tap") || left.matches(".*[0-9].*") || left.startsWith("sacrifice")
					|| left.startsWith("discard") || left.startsWith("exile") || left.startsWith("return")
					|| left.startsWith("pay") || left.startsWith("remove")) {
				// "untap" is already matched by contains("tap"), so it needs no
				// separate case.
				return true;
			}
		}
		return false;
	}

	private record CopyLimit(int max, boolean unlimited, DeckIssueCode exceededCode) {
		private static CopyLimit noLimit() {
			return new CopyLimit(Integer.MAX_VALUE, true, DeckIssueCode.MAX_COPIES_EXCEEDED);
		}
	}
}
