package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckImportService;
import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckValidationService;
import com.deckbuilder.mtgdeckbuilder.application.importing.DeckListImportParser;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardPrintingCandidate;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckImportHasUnresolvedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckTooLargeException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateCardException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidImportTextException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.StaleDeckVersionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportSection;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class DeckImportServiceImpl implements DeckImportService {

	private static final int MAX_TEXT_LENGTH = 100_000;
	private static final int MAX_NON_EMPTY_LINES = 1_000;
	private static final int MAX_ROWS_PER_BOARD = 250;
	private static final int MAX_ROW_QUANTITY = 9_999;
	private static final int MAX_COMMANDERS = 2;

	private final DeckRepository deckRepository;
	private final CardRepository cardRepository;
	private final CardInDeckRepository cardInDeckRepository;
	private final DeckCommanderRepository deckCommanderRepository;
	private final FormatRepository formatRepository;
	private final DeckService deckService;
	private final DeckValidationService deckValidationService;
	private final CurrentActorProvider currentActorProvider;
	private final DeckEntityMapper deckEntityMapper;
	private final DeckAccessPolicy deckAccessPolicy;
	private final TransactionTemplate readSnapshotTransaction;
	private final TransactionTemplate writeTransaction;

	public DeckImportServiceImpl(DeckRepository deckRepository, CardRepository cardRepository,
			CardInDeckRepository cardInDeckRepository, DeckCommanderRepository deckCommanderRepository,
			FormatRepository formatRepository, DeckService deckService, DeckValidationService deckValidationService,
			PlatformTransactionManager transactionManager, CurrentActorProvider currentActorProvider,
			DeckEntityMapper deckEntityMapper, DeckAccessPolicy deckAccessPolicy) {
		this.deckRepository = deckRepository;
		this.cardRepository = cardRepository;
		this.cardInDeckRepository = cardInDeckRepository;
		this.deckCommanderRepository = deckCommanderRepository;
		this.formatRepository = formatRepository;
		this.deckService = deckService;
		this.deckValidationService = deckValidationService;
		this.currentActorProvider = currentActorProvider;
		this.deckEntityMapper = deckEntityMapper;
		this.deckAccessPolicy = deckAccessPolicy;
		this.readSnapshotTransaction = new TransactionTemplate(transactionManager);
		this.readSnapshotTransaction.setReadOnly(true);
		this.readSnapshotTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
		this.writeTransaction = new TransactionTemplate(transactionManager);
	}

	@Override
	public DeckImportResult importDeck(Long deckId, DeckImportMode mode, String text, boolean dryRun) {
		return importDeck(deckId, mode, text, dryRun, null);
	}

	@Override
	public DeckImportResult importDeck(Long deckId, DeckImportMode mode, String text, boolean dryRun,
			Long expectedVersion) {
		final TransactionTemplate transaction = dryRun ? this.readSnapshotTransaction : this.writeTransaction;
		return transaction.execute(status -> importInTransaction(deckId, mode, text, dryRun, expectedVersion));
	}

	private DeckImportResult importInTransaction(Long deckId, DeckImportMode mode, String text, boolean dryRun,
			Long expectedVersion) {
		final DeckEntity deck = dryRun
				? this.deckRepository.findById(deckId).orElseThrow(() -> new DeckNotFoundException(deckId))
				: loadForWrite(deckId);
		this.deckAccessPolicy.requireWrite(this.deckEntityMapper.toModel(deck),
				this.currentActorProvider.currentActorOrNull());
		requireEditable(deck);
		if (!dryRun && expectedVersion != null) {
			final Long current = deck.getVersion() != null ? deck.getVersion() : 1L;
			if (!current.equals(expectedVersion)) {
				throw new StaleDeckVersionException(deck.getId(), expectedVersion, current);
			}
		}

		validateText(text);
		final DeckListImportParser.ParseResult parsed = DeckListImportParser.parse(text);
		if (parsed.cardLines() == 0) {
			throw new InvalidImportTextException("Import text contains no card lines");
		}
		checkBoardRowLimit(parsed.lines());

		final FormatEntity format = this.formatRepository.findById(deck.getFormatId())
			.orElseThrow(() -> new FormatNotFoundException(deck.getFormatId()));
		final boolean commanderFormat = format.isRequiresCommander();
		final List<CardInDeckEntity> existingRows = this.cardInDeckRepository.findByDeckId(deckId);
		final List<Long> existingCommanders = mode == DeckImportMode.MERGE && commanderFormat
				? this.deckCommanderRepository.findByDeckId(deckId)
					.stream()
					.map(DeckCommanderEntity::getCardId)
					.toList()
				: List.of();
		final Set<Long> existingMainCardIds = existingRows.stream()
			.filter(row -> "main".equals(row.getSection()))
			.map(CardInDeckEntity::getCardId)
			.collect(Collectors.toSet());

		final Resolution resolution = resolve(parsed.lines());
		final Composition composition = applyCompositionRules(resolution.resolved(), commanderFormat,
				existingCommanders, mode == DeckImportMode.MERGE ? existingMainCardIds : Set.of());

		final List<DeckImportIssue> issues = new ArrayList<>(parsed.issues());
		issues.addAll(resolution.issues());
		issues.addAll(composition.issues());

		final Long companion = mode == DeckImportMode.MERGE
				? (composition.companion() != null ? composition.companion() : deck.getCompanionCardId())
				: composition.companion();
		final PreparedRows rows = prepareRows(mode, composition.importable(), issues, existingRows);
		final Set<Long> affectedCardIds = mode == DeckImportMode.REPLACE
				? rows.quantities().keySet().stream()
					.filter(key -> !"maybeboard".equals(key.section()))
					.map(RowKey::cardId)
					.collect(Collectors.toSet())
				: composition.importable().stream()
					.filter(entry -> !"maybeboard".equals(entry.section()))
					.filter(entry -> issues.stream().noneMatch(issue ->
							issue.getCode() == DeckImportIssueCode.QUANTITY_LIMIT
									&& issue.getLine() == entry.line().line()))
					.map(entry -> entry.printing().id())
					.collect(Collectors.toSet());
		final List<CardInDeckEntity> proposedRows = rows.quantities().entrySet().stream()
			.map(entry -> CardInDeckEntity.builder()
				.deckId(deckId)
				.cardId(entry.getKey().cardId())
				.quantity(entry.getValue())
				.section(entry.getKey().section())
				.finish(entry.getKey().finish())
				.build())
			.toList();
		final Optional<DeckValidationService.CopyLimitViolation> copyLimit = this.deckValidationService
			.checkCopyLimits(deck, proposedRows, affectedCardIds);
		if (copyLimit != null && copyLimit.isPresent()) {
			final DeckValidationService.CopyLimitViolation violation = copyLimit.get();
			final Importable source = composition.importable().stream()
				.filter(entry -> entry.printing().id().equals(violation.cardId()))
				.findFirst()
				.orElseThrow();
			issues.add(issue(source.line(), DeckImportIssueCode.COPY_LIMIT,
					String.format("%s: %d copies exceed the limit of %d.", violation.cardName(),
							violation.currentQuantity(), violation.maxAllowed())));
			if (!dryRun && mode != DeckImportMode.REPLACE) {
				throw new DuplicateCardException(violation.cardName(), violation.currentQuantity(),
						violation.maxAllowed());
			}
		}
		final int resolvedLines = resolution.resolved().size();
		final int unresolvedLines = parsed.cardLines() - resolvedLines;
		final DeckImportSummary summary = DeckImportSummary.builder()
			.lines(parsed.cardLines())
			.resolved(resolvedLines)
			.unresolved(unresolvedLines)
			.ignored(parsed.ignored())
			.build();

		if (dryRun) {
			return DeckImportResult.builder()
				.dryRun(true)
				.summary(summary)
				.issues(issues)
				.build();
		}

		// Replace is all-or-nothing: any parser, resolution, composition or
		// quantity-limit issue aborts before the existing rows are touched.
		if (mode == DeckImportMode.REPLACE && !issues.isEmpty()) {
			throw new DeckImportHasUnresolvedException(issues.size());
		}

		final List<Long> commanders = mode == DeckImportMode.MERGE
				? mergeCommanders(existingCommanders, composition.commanders())
				: composition.commanders();
		persist(deck, rows, existingRows, commanders, companion);

		final DeckService.DeckWithValidation updated = this.deckService.buildWithValidation(deck);
		return DeckImportResult.builder().dryRun(false).summary(summary).issues(issues)
			.deck(updated.deck()).validation(updated.validation()).build();
	}

	/**
	 * Parses and resolves every syntactically valid card line. Lines keep their
	 * original line number so issues can point at the source text.
	 */
	private Resolution resolve(List<DeckListImportParser.Line> lines) {
		final Set<String> names = new LinkedHashSet<>();
		final Set<String> setCodes = new LinkedHashSet<>();
		final Set<String> collectorNumbers = new LinkedHashSet<>();
		for (final DeckListImportParser.Line line : lines) {
			if (line.setCode() == null) {
				names.add(normalize(line.name()));
			} else {
				setCodes.add(normalize(line.setCode()));
				collectorNumbers.add(normalize(line.collectorNumber()));
			}
		}

		final List<CardPrintingCandidate> byName = names.isEmpty() ? List.of()
				: this.cardRepository.findPrintingsByNames(names);
		final List<CardPrintingCandidate> byPrinting = setCodes.isEmpty() ? List.of()
				: this.cardRepository.findPrintingsBySetCodes(setCodes, collectorNumbers);
		final Map<String, List<CardPrintingCandidate>> printingIndex = new HashMap<>();
		for (final CardPrintingCandidate candidate : byPrinting) {
			printingIndex.computeIfAbsent(printingKey(candidate.setCode(), candidate.collectorNumber()),
					key -> new ArrayList<>()).add(candidate);
		}

		final List<DeckImportIssue> issues = new ArrayList<>();
		final List<Resolved> resolved = new ArrayList<>();
		for (final DeckListImportParser.Line line : lines) {
			final CardPrintingCandidate chosen;
			if (line.setCode() == null) {
				chosen = choose(byName, line.name());
				if (chosen == null) {
					issues.add(issue(line, DeckImportIssueCode.CARD_NOT_FOUND,
							"Card '" + line.name() + "' was not found in the catalogue."));
				}
			} else {
				final List<CardPrintingCandidate> candidates = printingIndex
					.getOrDefault(printingKey(line.setCode(), line.collectorNumber()), List.of());
				chosen = choose(candidates, line.name());
				if (chosen == null) {
					issues.add(issue(line, DeckImportIssueCode.PRINTING_NOT_FOUND,
							"Printing (" + line.setCode() + ") " + line.collectorNumber() + " for '"
									+ line.name() + "' was not found."));
				}
			}
			if (chosen != null) {
				resolved.add(new Resolved(line, chosen));
			}
		}
		return new Resolution(resolved, issues);
	}

	/**
	 * Applies section and commander rules. Commander lines are folded into the
	 * main board, which is how commanders are stored.
	 */
	private Composition applyCompositionRules(List<Resolved> resolved, boolean commanderFormat,
			List<Long> existingCommanders, Set<Long> existingMainCardIds) {
		final List<DeckImportIssue> issues = new ArrayList<>();
		final List<Importable> importable = new ArrayList<>();
		final Set<Long> commanders = new LinkedHashSet<>(existingCommanders);
		final Set<Long> seenCommanders = new LinkedHashSet<>(existingCommanders);
		Long companion = null;

		for (final Resolved entry : resolved) {
			final DeckListImportParser.Line line = entry.line();
			if (line.section() == DeckImportSection.COMPANION) {
				if (line.quantity() != 1) {
					issues.add(issue(line, DeckImportIssueCode.INVALID_QUANTITY,
							"Companion lines must have quantity 1."));
					continue;
				}
				if (companion != null) {
					issues.add(issue(line, DeckImportIssueCode.TOO_MANY_COMPANIONS,
							"A deck can have at most one companion."));
					continue;
				}
				companion = entry.printing().id();
				continue;
			}
			if (line.section() == DeckImportSection.COMMANDER) {
				if (!commanderFormat) {
					issues.add(issue(line, DeckImportIssueCode.COMMANDERS_NOT_ALLOWED,
							"Commanders are not allowed in this format."));
					continue;
				}
				if (line.quantity() != 1) {
					issues.add(issue(line, DeckImportIssueCode.INVALID_QUANTITY,
							"Commander lines must have quantity 1."));
					continue;
				}
				final Long cardId = entry.printing().id();
				if (seenCommanders.contains(cardId)) {
					// The same commander listed twice is a duplicate, not a second row.
					continue;
				}
				if (commanders.size() >= MAX_COMMANDERS) {
					issues.add(issue(line, DeckImportIssueCode.TOO_MANY_COMMANDERS,
							"A deck can have at most two commanders."));
					continue;
				}
				commanders.add(cardId);
				seenCommanders.add(cardId);
				if (!existingMainCardIds.contains(cardId)) {
					importable.add(new Importable(line, entry.printing(), "main", 1));
				}
				continue;
			}
			if (line.section() == DeckImportSection.SIDEBOARD) {
				if (commanderFormat) {
					issues.add(issue(line, DeckImportIssueCode.SIDEBOARD_NOT_ALLOWED,
							"Commander decks cannot have a sideboard."));
					continue;
				}
				importable.add(new Importable(line, entry.printing(), "sideboard", line.quantity()));
				continue;
			}
			if (line.section() == DeckImportSection.MAYBEBOARD) {
				importable.add(new Importable(line, entry.printing(), "maybeboard", line.quantity()));
				continue;
			}
			importable.add(new Importable(line, entry.printing(), "main", line.quantity()));
		}
		return new Composition(importable, List.copyOf(commanders), companion, issues);
	}

	/**
	 * Builds the final row map. Merge starts from the stored rows; replace starts
	 * empty. Rows are keyed by {@code (card_id, section, finish)}.
	 */
	private PreparedRows prepareRows(DeckImportMode mode, List<Importable> importable,
			List<DeckImportIssue> issues, List<CardInDeckEntity> existingRows) {
		final Map<RowKey, Integer> quantities = new LinkedHashMap<>();
		for (final CardInDeckEntity row : existingRows) {
			final RowKey key = new RowKey(row.getCardId(), row.getSection(), finishOf(row.getFinish()));
			if (mode == DeckImportMode.MERGE) {
				quantities.merge(key, row.getQuantity(), Integer::sum);
			}
		}

		for (final Importable entry : importable) {
			final RowKey key = new RowKey(entry.printing().id(), entry.section(), finishOf(entry.line().finish()));
			final int current = quantities.getOrDefault(key, 0);
			final long merged = (long) current + entry.quantity();
			if (merged > MAX_ROW_QUANTITY) {
				issues.add(issue(entry.line(), DeckImportIssueCode.QUANTITY_LIMIT,
						"Merging this line would exceed " + MAX_ROW_QUANTITY + " copies."));
				continue;
			}
			quantities.put(key, (int) merged);
		}
		return new PreparedRows(quantities);
	}

	private void persist(DeckEntity deck, PreparedRows rows, List<CardInDeckEntity> existingRows,
			List<Long> commanders, Long companion) {
		final Long deckId = deck.getId();
		final Map<RowKey, CardInDeckEntity> storedRows = existingRows.stream()
			.collect(Collectors.toMap(row -> new RowKey(row.getCardId(), row.getSection(), finishOf(row.getFinish())),
					row -> row));
		for (final Map.Entry<RowKey, CardInDeckEntity> stored : storedRows.entrySet()) {
			final Integer quantity = rows.quantities().get(stored.getKey());
			if (quantity == null) {
				this.cardInDeckRepository.delete(stored.getValue());
			} else if (quantity != stored.getValue().getQuantity()) {
				stored.getValue().setQuantity(quantity);
			}
		}
		for (final Map.Entry<RowKey, Integer> desired : rows.quantities().entrySet()) {
			if (!storedRows.containsKey(desired.getKey())) {
				final RowKey key = desired.getKey();
				this.cardInDeckRepository.save(CardInDeckEntity.builder()
					.cardId(key.cardId())
					.deckId(deckId)
					.quantity(desired.getValue())
					.section(key.section())
					.finish(key.finish())
					.build());
			}
		}
		this.cardInDeckRepository.flush();

		this.deckCommanderRepository.deleteByDeckId(deckId);
		// Commanders use an assigned key: flushing the delete first keeps the
		// reinsertion of a kept commander from being merged into the deleted row.
		this.deckCommanderRepository.flush();
		for (final Long cardId : new LinkedHashSet<>(commanders)) {
			this.deckCommanderRepository.save(new DeckCommanderEntity(deckId, cardId));
		}
		deck.setCompanionCardId(companion);

		if (!DeckStatus.DRAFT.getValue().equals(deck.getStatus())) {
			deck.setReviewNote(null);
			deck.setReviewedAt(null);
			deck.setReviewedBy(null);
		}
		deck.setStatus(DeckStatus.DRAFT.getValue());
		deck.setPublishedAt(null);
		deck.setSubmittedAt(null);
		deck.setModified(LocalDateTime.now());
		final long currentVersion = deck.getVersion() != null ? deck.getVersion() : 1L;
		deck.setVersion(currentVersion + 1L);
		applyCoverPolicy(deck);
	}

	private DeckEntity loadForWrite(Long deckId) {
		Optional<DeckEntity> locked = this.deckRepository.findByIdForUpdate(deckId);
		if (locked.isEmpty()) {
			locked = this.deckRepository.findById(deckId);
		}
		return locked.orElseThrow(() -> new DeckNotFoundException(deckId));
	}

	private void applyCoverPolicy(DeckEntity deck) {
		if (deck.isCoverManual() && deck.getCoverCardId() != null
				&& this.cardInDeckRepository.existsByDeckIdAndCardId(deck.getId(), deck.getCoverCardId())) {
			return;
		}
		deck.setCoverManual(false);
		final List<Long> nonLand = this.cardInDeckRepository.findLatestNonLandMainCard(deck.getId());
		if (!nonLand.isEmpty()) {
			deck.setCoverCardId(nonLand.getFirst());
			return;
		}
		final List<Long> first = this.cardInDeckRepository.findFirstMainCard(deck.getId());
		deck.setCoverCardId(first.isEmpty() ? null : first.getFirst());
	}

	private static List<Long> mergeCommanders(List<Long> existing, List<Long> imported) {
		final Set<Long> merged = new LinkedHashSet<>(existing);
		merged.addAll(imported);
		return List.copyOf(merged);
	}

	private static CardPrintingCandidate choose(Collection<CardPrintingCandidate> candidates, String requestedName) {
		if (candidates.isEmpty()) {
			return null;
		}
		final String requested = normalize(requestedName);
		final Comparator<CardPrintingCandidate> order = Comparator
			.comparingInt((CardPrintingCandidate candidate) -> nameRank(candidate.name(), requested))
			// max() picks the greatest; null dates must sort as the oldest candidate.
			.thenComparing(CardPrintingCandidate::releasedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
			.thenComparing(candidate -> normalize(candidate.collectorNumber()),
					Comparator.nullsLast(Comparator.naturalOrder()))
			.thenComparing(CardPrintingCandidate::id);
		return candidates.stream()
			.filter(candidate -> nameRank(candidate.name(), requested) > 0)
			.max(order)
			.orElse(null);
	}

	/**
	 * 2 = full English name, 1 = front face, 0 = no match. A full name always
	 * wins over a front-face match, and the newest printing wins ties.
	 */
	private static int nameRank(String candidateName, String requested) {
		final String normalizedCandidate = normalize(candidateName);
		if (normalizedCandidate.equals(requested)) {
			return 2;
		}
		return frontFace(normalizedCandidate).equals(requested) ? 1 : 0;
	}

	private static String frontFace(String name) {
		final int separator = name.indexOf(" // ");
		return separator < 0 ? name : name.substring(0, separator);
	}

	private static String printingKey(String setCode, String collectorNumber) {
		return normalize(setCode) + '\u0000' + normalize(collectorNumber);
	}

	private static String normalize(String value) {
		return value.trim().toLowerCase(Locale.ROOT);
	}

	private static String finishOf(String finish) {
		return switch (finish) {
			case "foil" -> "foil";
			case "etched" -> "etched";
			default -> "nonfoil";
		};
	}

	private static void validateText(String text) {
		if (text.length() > MAX_TEXT_LENGTH) {
			throw new InvalidImportTextException(
					"Import text exceeds " + MAX_TEXT_LENGTH + " characters");
		}
		int nonEmpty = 0;
		for (final String line : text.split("\\R", -1)) {
			if (!line.trim().isEmpty() && ++nonEmpty > MAX_NON_EMPTY_LINES) {
				throw new InvalidImportTextException(
						"Import text exceeds " + MAX_NON_EMPTY_LINES + " non-empty lines");
			}
		}
	}

	private static void checkBoardRowLimit(List<DeckListImportParser.Line> lines) {
		final Map<DeckImportSection, Integer> counts = new EnumMap<>(DeckImportSection.class);
		for (final DeckListImportParser.Line line : lines) {
			if (line.section() == DeckImportSection.COMPANION) {
				continue;
			}
			final DeckImportSection target = line.section() == DeckImportSection.COMMANDER
					? DeckImportSection.MAIN
					: line.section();
			counts.merge(target, 1, Integer::sum);
		}
		for (final Map.Entry<DeckImportSection, Integer> entry : counts.entrySet()) {
			if (entry.getValue() > MAX_ROWS_PER_BOARD) {
				throw new DeckTooLargeException(
						"A board cannot contain more than " + MAX_ROWS_PER_BOARD + " imported lines");
			}
		}
	}

	private static void requireEditable(DeckEntity deck) {
		if (DeckStatus.PUBLISHED.getValue().equals(deck.getStatus())) {
			throw new InvalidDeckCompositionException("Published decks are read-only");
		}
	}

	private static DeckImportIssue issue(DeckListImportParser.Line line, DeckImportIssueCode code, String message) {
		return DeckImportIssue.builder()
			.line(line.line())
			.text(line.text())
			.code(code)
			.message(message)
			.build();
	}

	private record Resolution(List<Resolved> resolved, List<DeckImportIssue> issues) {
	}

	private record Resolved(DeckListImportParser.Line line, CardPrintingCandidate printing) {
	}

	private record Composition(List<Importable> importable, List<Long> commanders, Long companion,
			List<DeckImportIssue> issues) {
	}

	private record Importable(DeckListImportParser.Line line, CardPrintingCandidate printing, String section,
			int quantity) {
	}

	private record RowKey(Long cardId, String section, String finish) {
	}

	private record PreparedRows(Map<RowKey, Integer> quantities) {
	}
}
