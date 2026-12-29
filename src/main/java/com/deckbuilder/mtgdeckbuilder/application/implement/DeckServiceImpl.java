package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckValidationService;
import com.deckbuilder.mtgdeckbuilder.application.NotificationService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckFolderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SqlLikePattern;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.CardNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotLegalException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DuplicateCardException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FolderNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidQueryParameterException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.StaleDeckVersionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
public class DeckServiceImpl implements DeckService {
	private static final int MAX_QUANTITY = 9999;
	private static final int VALIDATION_BATCH_SIZE = 100;
	private static final int MAX_VALIDATION_FILTER_DECKS = 1_000;

	private final DeckRepository deckRepository;
	private final DeckEntityMapper deckEntityMapper;
	private final CardInDeckRepository cardInDeckRepository;
	private final CardRepository cardRepository;
	private final SetRepository setRepository;
	private final DeckValidationService deckValidationService;
	private final DeckCommanderRepository deckCommanderRepository;
	private final DeckFolderRepository deckFolderRepository;
	private final NotificationService notificationService;
	private final UserRepository userRepository;
	private final CurrentActorProvider currentActorProvider;
	private final DeckAccessPolicy deckAccessPolicy;

	@Override
	public List<Deck> getAll(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status,
			Actor viewer) {
		return getAllPage(pageSize, pageNumber, userId, formatId, status, viewer).getDecks();
	}

	@Override
	public DeckListResult getAllPage(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status,
			Actor viewer) {
		return getAllPage(pageSize, pageNumber, userId, formatId, status, null, null, null, viewer);
	}

	@Override
	public DeckListResult getAllPage(int pageSize, int pageNumber, Long userId, Long formatId, DeckStatus status,
			String name, Boolean hasIssues, ValidationStatus validationStatus, Actor viewer) {
		final VisiblePage visible = this.resolveVisiblePage(pageSize, pageNumber, userId, formatId, status, name,
				hasIssues, validationStatus, viewer, false);
		return DeckListResult.of(this.withCards(visible.entities()), visible.totalCount());
	}

	@Override
	public DeckSummaryListResult getSummaryPage(int pageSize, int pageNumber, Long userId, Long formatId,
			DeckStatus status, Actor viewer) {
		return getSummaryPage(pageSize, pageNumber, userId, formatId, status, null, null, null, false, viewer);
	}

	@Override
	public DeckSummaryListResult getSummaryPage(int pageSize, int pageNumber, Long userId, Long formatId,
			DeckStatus status, String name, Boolean hasIssues, ValidationStatus validationStatus,
			boolean includeValidation, Actor viewer) {
		final VisiblePage visible = this.resolveVisiblePage(pageSize, pageNumber, userId, formatId, status, name,
				hasIssues, validationStatus, viewer, includeValidation || status == DeckStatus.PENDING_REVIEW);
		final List<DeckEntity> entities = visible.entities();
		final int totalCount = visible.totalCount();
		if (entities.isEmpty()) {
			return DeckSummaryListResult.of(List.of(), totalCount);
		}

		final List<Long> deckIds = entities.stream().map(DeckEntity::getId).toList();
		final Map<Long, Map<String, Integer>> countsByDeck = new HashMap<>();
		for (final CardInDeckRepository.SectionCount row : this.cardInDeckRepository
			.sumQuantitiesByDeckIds(deckIds)) {
			if (row.getDeckId() == null || row.getSection() == null) {
				continue;
			}
			final int quantity = row.getQuantity() == null ? 0 : row.getQuantity().intValue();
			countsByDeck.computeIfAbsent(row.getDeckId(), key -> new HashMap<>())
				.merge(row.getSection(), quantity, Integer::sum);
		}

		final Map<Long, String> usernames = this.userRepository
			.findAllById(entities.stream().map(DeckEntity::getUserId).distinct().toList())
			.stream()
			.collect(Collectors.toMap(user -> user.getId(), user -> user.getUsername()));
		final Map<Long, DeckValidationResult> validations = visible.validations();

		final List<DeckSummary> summaries = entities.stream()
			.map(entity -> toDeckSummary(entity, countsByDeck.getOrDefault(entity.getId(), Map.of()),
					usernames.get(entity.getUserId()), validations.get(entity.getId())))
			.toList();
		return DeckSummaryListResult.of(summaries, totalCount);
	}

	private VisiblePage resolveVisiblePage(int pageSize, int pageNumber, Long userId, Long formatId,
			DeckStatus status, String name, Boolean hasIssues, ValidationStatus validationStatus, Actor viewer,
			boolean computePageValidation) {
		final Long viewerId = viewer != null ? viewer.userId() : null;
		final boolean admin = viewer != null && viewer.admin();
		final String statusValue = status != null ? status.getValue() : null;
		final String namePattern = SqlLikePattern.contains(name);
		final boolean validationFilter = hasIssues != null || validationStatus != null;
		if (validationFilter) {
			final long offset = (long) pageNumber * pageSize;
			final List<DeckEntity> pageEntities = new ArrayList<>(pageSize);
			final Map<Long, DeckValidationResult> pageValidations = new HashMap<>();
			int totalCount = 0;
			int scanned = 0;
			Pageable batchPage = PageRequest.of(0, VALIDATION_BATCH_SIZE, Sort.by("id").ascending());
			while (true) {
				final Page<DeckEntity> batch = this.queryVisible(userId, formatId, statusValue, namePattern, viewerId,
						admin, batchPage);
				if (batch.isEmpty()) {
					break;
				}
				final Map<Long, DeckValidationResult> batchValidations = this.deckValidationService
					.evaluateAll(batch.getContent());
				for (final DeckEntity entity : batch.getContent()) {
					final DeckValidationResult validation = batchValidations.get(entity.getId());
					if (matchesValidation(validation, hasIssues, validationStatus)) {
						if (totalCount >= offset && pageEntities.size() < pageSize) {
							pageEntities.add(entity);
							if (validation != null) {
								pageValidations.put(entity.getId(), validation);
							}
						}
						totalCount++;
					}
				}
				scanned += batch.getNumberOfElements();
				if (!batch.hasNext()) {
					break;
				}
				if (scanned >= MAX_VALIDATION_FILTER_DECKS) {
					throw new InvalidQueryParameterException(String.format(
							"The validation filter matches too many visible decks (limit: %d); narrow the filters",
							MAX_VALIDATION_FILTER_DECKS));
				}
				batchPage = batch.nextPageable();
			}
			return new VisiblePage(pageEntities, totalCount, pageValidations);
		}
		final Pageable pageable = PageRequest.of(pageNumber, pageSize);
		final Page<DeckEntity> page = this.queryVisible(userId, formatId, statusValue, namePattern, viewerId, admin,
				pageable);
		final List<DeckEntity> entities = page.getContent();
		final Map<Long, DeckValidationResult> validations = computePageValidation && !entities.isEmpty()
				? this.deckValidationService.evaluateAll(entities)
				: Map.of();
		return new VisiblePage(entities, PaginationConfig.toCount(page.getTotalElements()), validations);
	}

	private Page<DeckEntity> queryVisible(Long userId, Long formatId, String statusValue, String namePattern,
			Long viewerId, boolean admin, Pageable pageable) {
		if (namePattern == null) {
			return this.deckRepository.searchVisible(userId, formatId, statusValue, viewerId, admin, pageable);
		}
		return this.deckRepository.searchVisibleWithName(userId, formatId, statusValue, namePattern, viewerId, admin,
				pageable);
	}

	private static boolean matchesValidation(DeckValidationResult validation, Boolean hasIssues,
			ValidationStatus validationStatus) {
		if (validation == null) {
			return false;
		}
		final boolean hasIssuesValue = validation.getIssues() != null && !validation.getIssues().isEmpty();
		if (hasIssues != null && hasIssues != hasIssuesValue) {
			return false;
		}
		return validationStatus == null || validation.getValidationStatus() == validationStatus;
	}

	private record VisiblePage(List<DeckEntity> entities, int totalCount,
			Map<Long, DeckValidationResult> validations) {
	}

	private static DeckSummary toDeckSummary(DeckEntity entity, Map<String, Integer> counts, String ownerUsername,
			DeckValidationResult validation) {
		return DeckSummary.builder()
			.id(entity.getId())
			.userId(entity.getUserId())
			.ownerUsername(ownerUsername)
			.deckName(entity.getName())
			.formatId(entity.getFormatId())
			.status(DeckStatus.fromValue(entity.getStatus()))
			.isPrivate(entity.getIsPrivate())
			.submittedAt(entity.getSubmittedAt())
			.errorCount(validation != null ? validation.getErrors().size() : null)
			.warningCount(validation != null ? validation.getWarnings().size() : null)
			.validationStatus(validation != null ? validation.getValidationStatus() : null)
			.folderId(entity.getFolderId())
			.coverCardId(entity.getCoverCardId())
			.coverArtCropUrl(entity.getCoverCard() != null ? entity.getCoverCard().getArtCropUrl() : null)
			.created(entity.getCreated())
			.modified(entity.getModified())
			.mainCount(counts.getOrDefault("main", 0))
			.sideboardCount(counts.getOrDefault("sideboard", 0))
			.maybeboardCount(counts.getOrDefault("maybeboard", 0))
			.build();
	}

	@Override
	public Optional<Deck> findById(Long id) {
		return this.deckRepository.findById(id).map(entity -> {
			this.requireRead(entity);
			return this.buildDeckWithCards(entity);
		});
	}

	@Override
	public Optional<Deck> findHeader(Long id) {
		return this.deckRepository.findById(id).map(entity -> {
			this.requireRead(entity);
			return this.deckEntityMapper.toModel(entity);
		});
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<DeckWithValidation> findWithValidation(Long id) {
		return this.deckRepository.findById(id).map(entity -> {
			this.requireRead(entity);
			return this.buildDeckWithValidation(entity);
		});
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<DeckWithValidation> findSharedWithValidation(Long id) {
		return this.deckRepository.findById(id).map(this::buildDeckWithValidation);
	}

	@Override
	@Transactional(readOnly = true)
	public DeckWithValidation buildWithValidation(DeckEntity deck) {
		this.requireRead(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	public List<Deck> findByUserId(Long userId, int pageSize, int pageNumber) {
		return findByUserIdPage(userId, pageSize, pageNumber).getDecks();
	}

	@Override
	public DeckListResult findByUserIdPage(Long userId, int pageSize, int pageNumber) {
		this.deckAccessPolicy.requireSelfOrAdmin(userId, this.currentActorProvider.currentActorOrNull());
		final Pageable pageable = PageRequest.of(pageNumber, pageSize);
		final Page<DeckEntity> page = this.deckRepository.findByUserId(userId, pageable);
		return DeckListResult.of(this.withCards(page.getContent()), PaginationConfig.toCount(page.getTotalElements()));
	}

	@Override
	public List<Deck> findByFormat(Long formatId) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final List<DeckEntity> visible = this.deckRepository.findByFormatId(formatId).stream()
				.filter(deck -> isReadable(deck, actor)).toList();
		return this.withCards(visible);
	}

	@Override
	@Transactional
	public Deck create(Deck deck) {
		return this.createWithValidation(deck).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation createWithValidation(Deck deck) {
		final Actor actor = this.currentActorProvider.requireActor();
		final LocalDateTime now = LocalDateTime.now();
		deck = deck.toBuilder().userId(actor.userId()).created(now).modified(now).build();

		DeckEntity entity = this.deckEntityMapper.toEntity(deck);
		// New decks are always drafts: format rules are not applied when saving.
		entity.setStatus(DeckStatus.DRAFT.getValue());
		entity.setVersion(1L);
		entity.setPublishedAt(null);
		entity = this.deckRepository.save(entity);

		final List<Deck.CardInDeck> normalizedCards = deck.getCards() == null
				? null
				: normalizeCards(entity.getId(), deck.getCards());
		if (normalizedCards != null) {
			this.checkCopyLimits(entity, copyRows(entity.getId(), normalizedCards));
		}
		final List<Long> commanderCardIds = reconcileCommanderIds(entity.getId(), deck.getCommanderCardIds(),
				normalizedCards);
		this.replaceDeckCards(entity.getId(), normalizedCards);
		this.replaceDeckCommanders(entity.getId(), commanderCardIds);
		this.applyCoverPolicy(entity);

		return this.buildDeckWithValidation(entity);
	}

	@Override
	@Transactional
	public Deck duplicate(Long sourceDeckId, String deckName, Long ownerUserId) {
		return this.duplicateWithValidation(sourceDeckId, deckName, ownerUserId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation duplicateWithValidation(Long sourceDeckId, String deckName, Long ownerUserId) {
		final DeckEntity source = this.deckRepository.findById(sourceDeckId)
			.orElseThrow(() -> new DeckNotFoundException(sourceDeckId));
		this.requireRead(source);
		final Actor actor = this.currentActorProvider.requireActor();
		return this.copyDeck(source, sourceDeckId, deckName, actor);
	}

	private DeckWithValidation copyDeck(DeckEntity source, Long sourceDeckId, String deckName, Actor actor) {
		final List<Deck.CardInDeck> cards = this.cardInDeckRepository.findByDeckId(sourceDeckId)
			.stream()
			.map(row -> new Deck.CardInDeck(null, row.getCardId(), null, row.getQuantity(), row.getSection(),
					row.getFinish()))
			.toList();
		final Deck copy = Deck.builder()
			.name(copyName(deckName, source.getName()))
			.description(source.getDescription())
			.formatId(source.getFormatId())
			.userId(actor.userId())
			.isPrivate(true)
			.tournament(source.getTournament())
			.parentDeckId(source.getId())
			.cards(cards)
			.commanderCardIds(this.commanderCardIds(sourceDeckId))
			.companionCardId(source.getCompanionCardId())
			.build();
		return this.createWithValidation(copy);
	}

	@Override
	@Transactional
	public DeckWithValidation copySharedWithValidation(Long sourceDeckId, String deckName, Long ownerUserId) {
		final Actor actor = this.currentActorProvider.requireActor();
		final DeckEntity source = this.deckRepository.findById(sourceDeckId)
			.orElseThrow(() -> new DeckNotFoundException(sourceDeckId));
		final DeckWithValidation copy = this.copyDeck(source, sourceDeckId, deckName, actor);
		final DeckEntity target = this.deckRepository.findById(copy.deck().getId())
			.orElseThrow(() -> new DeckNotFoundException(copy.deck().getId()));
		if (source.getCoverCardId() != null
				&& this.cardInDeckRepository.existsByDeckIdAndCardId(target.getId(), source.getCoverCardId())) {
			target.setCoverCardId(source.getCoverCardId());
			target.setCoverManual(source.isCoverManual());
			return this.buildDeckWithValidation(target);
		}
		return copy;
	}

	private static String copyName(String requested, String sourceName) {
		if (requested != null && !requested.isBlank()) {
			final String trimmed = requested.trim();
			return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
		}
		final String base = sourceName == null || sourceName.isBlank() ? "Deck" : sourceName;
		final String prefix = "Copy of ";
		final int max = 100;
		if (prefix.length() + base.length() <= max) {
			return prefix + base;
		}
		return prefix + base.substring(0, max - prefix.length());
	}

	@Override
	@Transactional
	public Deck update(Long id, Deck deck) {
		return this.updateWithValidation(id, deck).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation updateWithValidation(Long id, Deck deck) {
		return updateWithValidation(id, deck, null);
	}

	@Override
	@Transactional
	public DeckWithValidation updateWithValidation(Long id, Deck deck, Long expectedVersion) {
		final DeckEntity existing = this.loadForWrite(id);
		requireEditable(existing);
		requireExpectedVersion(existing, expectedVersion);

		final LocalDateTime now = LocalDateTime.now();
		deck = deck.toBuilder().id(id).userId(existing.getUserId()).created(existing.getCreated()).modified(now)
				.build();
		// is_private is optional in the contract; omitting it must not wipe the
		// stored value or violate the NOT NULL column (PrePersist does not run
		// on updates).
		if (deck.getIsPrivate() == null) {
			deck = deck.toBuilder().isPrivate(existing.getIsPrivate()).build();
		}
		final List<Deck.CardInDeck> normalizedCards = deck.getCards() == null
				? null
				: normalizeCards(id, deck.getCards());
		final Long incomingFormatId = deck.getFormatId();
		final List<CardInDeckEntity> copyLimitRows;
		if (normalizedCards != null) {
			copyLimitRows = copyRows(id, normalizedCards);
		} else if (incomingFormatId != null && !Objects.equals(incomingFormatId, existing.getFormatId())) {
			copyLimitRows = this.cardInDeckRepository.findByDeckId(id);
		} else {
			copyLimitRows = null;
		}
		if (copyLimitRows != null) {
			// Copy limits must use the incoming format without mutating the stored
			// entity before validation succeeds, including format-only updates that
			// keep the stored deck_contents.
			final Long previousFormatId = existing.getFormatId();
			existing.setFormatId(incomingFormatId);
			try {
				this.checkCopyLimits(existing, copyLimitRows);
			} finally {
				existing.setFormatId(previousFormatId);
			}
		}
		final List<Long> commanderCardIds = reconcileCommanderIds(id, deck.getCommanderCardIds(), normalizedCards);

		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(existing.getStatus());
		DeckEntity entity = existing;
		this.deckEntityMapper.updateEntity(deck, entity);
		// Editing a published or pending deck returns it to draft (ADR-007) and
		// discards the previous review note so it cannot read as a rejection.
		markDraftAfterEdit(entity, wasDraft);
		incrementVersion(entity);
		entity = this.deckRepository.save(entity);

		this.replaceDeckCards(id, normalizedCards);
		this.replaceDeckCommanders(id, commanderCardIds);
		this.applyCoverPolicy(entity);

		return this.buildDeckWithValidation(entity);
	}

	@Override
	@Transactional
	public boolean deleteById(Long id) {
		return deleteById(id, null);
	}

	@Override
	@Transactional
	public boolean deleteById(Long id, Long expectedVersion) {
		if (!this.deckRepository.existsById(id)) {
			return false;
		}
		final DeckEntity deck = this.loadForWrite(id);
		requireExpectedVersion(deck, expectedVersion);
		if (expectedVersion == null) {
			this.deckRepository.deleteById(id);
		} else {
			this.deckRepository.delete(deck);
		}
		return true;
	}

	@Override
	@Transactional(readOnly = true)
	public DeckValidationResult validate(Long deckId) {
		final DeckEntity deck = this.deckRepository.findById(deckId)
				.orElseThrow(() -> new DeckNotFoundException(deckId));
		this.requireRead(deck);
		return this.deckValidationService.evaluate(deckId);
	}

	@Override
	@Transactional
	public Deck submitForReview(Long deckId) {
		return this.submitForReviewWithValidation(deckId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation submitForReviewWithValidation(Long deckId) {
		return submitForReviewWithValidation(deckId, null);
	}

	@Override
	@Transactional
	public DeckWithValidation submitForReviewWithValidation(Long deckId, Long expectedVersion) {
		final DeckEntity entity = this.loadForWrite(deckId);
		requireExpectedVersion(entity, expectedVersion);
		if (!DeckStatus.DRAFT.getValue().equals(entity.getStatus())) {
			throw new InvalidDeckCompositionException("Only draft decks can be submitted for review");
		}
		final DeckContext context = this.loadContext(deckId);
		final DeckValidationResult validation = this.deckValidationService.evaluate(entity, context.rows(),
				context.cardsById(), context.commanderCardIds());
		if (validation.hasErrors()) {
			throw new DeckNotLegalException(deckId, validation);
		}
		entity.setStatus(DeckStatus.PENDING_REVIEW.getValue());
		entity.setSubmittedAt(LocalDateTime.now());
		entity.setPublishedAt(null);
		entity.setReviewedAt(null);
		entity.setReviewedBy(null);
		entity.setReviewNote(null);
		incrementVersion(entity);
		final DeckEntity saved = this.deckRepository.save(entity);
		return this.buildDeckWithValidation(saved, context,
				withStatus(validation, DeckStatus.PENDING_REVIEW));
	}

	@Override
	@Transactional
	public Deck review(Long deckId, DeckReviewDecision decision, String note, Long reviewerId) {
		return this.reviewWithValidation(deckId, decision, note, reviewerId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation reviewWithValidation(Long deckId, DeckReviewDecision decision, String note,
			Long reviewerId) {
		return reviewWithValidation(deckId, decision, note, reviewerId, null);
	}

	@Override
	@Transactional
	public DeckWithValidation reviewWithValidation(Long deckId, DeckReviewDecision decision, String note,
			Long reviewerId, Long expectedVersion) {
		final Actor reviewer = this.currentActorProvider.requireActor();
		this.deckAccessPolicy.requireAdmin(reviewer);
		final DeckEntity entity = this.loadForWrite(deckId);
		if (reviewer.userId().equals(entity.getUserId())) {
			throw new ForbiddenOperationException("You cannot review your own deck");
		}
		requireExpectedVersion(entity, expectedVersion);
		if (!DeckStatus.PENDING_REVIEW.getValue().equals(entity.getStatus())) {
			throw new InvalidDeckCompositionException("Deck is not pending review");
		}
		if (decision == DeckReviewDecision.REJECT && (note == null || note.isBlank())) {
			throw new InvalidDeckCompositionException("A rejection note is required");
		}
		final DeckContext context = this.loadContext(deckId);
		final DeckValidationResult validation = this.deckValidationService.evaluate(entity, context.rows(),
				context.cardsById(), context.commanderCardIds());
		if (decision == DeckReviewDecision.APPROVE && validation.hasErrors()) {
			throw new DeckNotLegalException(deckId, validation);
		}
		final DeckStatus nextStatus;
		if (decision == DeckReviewDecision.APPROVE) {
			entity.setStatus(DeckStatus.PUBLISHED.getValue());
			entity.setPublishedAt(LocalDateTime.now());
			entity.setIsPrivate(false);
			nextStatus = DeckStatus.PUBLISHED;
		} else {
			entity.setStatus(DeckStatus.DRAFT.getValue());
			entity.setPublishedAt(null);
			nextStatus = DeckStatus.DRAFT;
		}
		entity.setSubmittedAt(null);
		entity.setReviewedAt(LocalDateTime.now());
		entity.setReviewedBy(reviewer.userId());
		entity.setReviewNote(note == null || note.isBlank() ? null : note.trim());
		incrementVersion(entity);
		final DeckEntity savedEntity = this.deckRepository.save(entity);
		final DeckWithValidation saved = this.buildDeckWithValidation(savedEntity, context,
				withStatus(validation, nextStatus));
		this.notificationService.notifyReview(entity.getUserId(), deckId, decision, entity.getReviewNote());
		return saved;
	}

	@Override
	@Transactional
	public Deck unpublish(Long deckId) {
		return this.unpublishWithValidation(deckId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation unpublishWithValidation(Long deckId) {
		return unpublishWithValidation(deckId, null);
	}

	@Override
	@Transactional
	public DeckWithValidation unpublishWithValidation(Long deckId, Long expectedVersion) {
		final DeckEntity entity = this.loadForWrite(deckId);
		requireExpectedVersion(entity, expectedVersion);
		entity.setStatus(DeckStatus.DRAFT.getValue());
		entity.setPublishedAt(null);
		entity.setSubmittedAt(null);
		incrementVersion(entity);
		final DeckEntity saved = this.deckRepository.save(entity);
		return this.buildDeckWithValidation(saved);
	}

	@Override
	@Transactional
	public Deck moveToFolder(Long deckId, Long folderId) {
		return this.moveToFolderWithValidation(deckId, folderId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation moveToFolderWithValidation(Long deckId, Long folderId) {
		return moveToFolderWithValidation(deckId, folderId, null);
	}

	@Override
	@Transactional
	public DeckWithValidation moveToFolderWithValidation(Long deckId, Long folderId, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireExpectedVersion(deck, expectedVersion);
		if (folderId != null) {
			this.deckFolderRepository.findByIdAndUserId(folderId, deck.getUserId())
				.orElseThrow(() -> new FolderNotFoundException(folderId));
		}
		deck.setFolderId(folderId);
		deck.setModified(LocalDateTime.now());
		incrementVersion(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	@Transactional
	public Deck setCover(Long deckId, Long cardId) {
		return this.setCoverWithValidation(deckId, cardId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation setCoverWithValidation(Long deckId, Long cardId) {
		return setCoverWithValidation(deckId, cardId, null);
	}

	@Override
	@Transactional
	public DeckWithValidation setCoverWithValidation(Long deckId, Long cardId, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireEditable(deck);
		requireExpectedVersion(deck, expectedVersion);
		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(deck.getStatus());
		if (cardId == null) {
			deck.setCoverManual(false);
			deck.setCoverCardId(this.resolveCover(deckId));
		} else {
			if (!this.cardInDeckRepository.existsByDeckIdAndCardId(deckId, cardId)) {
				throw new InvalidDeckCompositionException("Cover card must belong to the deck");
			}
			deck.setCoverCardId(cardId);
			deck.setCoverManual(true);
		}
		markDraftAfterEdit(deck, wasDraft);
		deck.setModified(LocalDateTime.now());
		incrementVersion(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	@Transactional
	public Deck setCompanion(Long deckId, Long cardId) {
		return this.setCompanionWithValidation(deckId, cardId).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation setCompanionWithValidation(Long deckId, Long cardId) {
		return setCompanionWithValidation(deckId, cardId, null);
	}

	@Override
	@Transactional
	public DeckWithValidation setCompanionWithValidation(Long deckId, Long cardId, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireEditable(deck);
		requireExpectedVersion(deck, expectedVersion);
		if (cardId != null && !this.cardRepository.existsById(cardId)) {
			throw new CardNotFoundException(cardId);
		}
		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(deck.getStatus());
		deck.setCompanionCardId(cardId);
		markDraftAfterEdit(deck, wasDraft);
		deck.setModified(LocalDateTime.now());
		incrementVersion(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	@Transactional
	public Deck addCard(Long deckId, Long cardId, int quantity, String section, String finish) {
		return this.addCardWithValidation(deckId, cardId, quantity, section, finish).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation addCardWithValidation(Long deckId, Long cardId, int quantity, String section,
			String finish) {
		return addCardWithValidation(deckId, cardId, quantity, section, finish, null);
	}

	@Override
	@Transactional
	public DeckWithValidation addCardWithValidation(Long deckId, Long cardId, int quantity, String section,
			String finish, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireEditableStatus(this.deckRepository.findStatusById(deckId).orElse(deck.getStatus()));

		if (quantity <= 0) {
			throw new InvalidDeckCompositionException("Quantity must be greater than 0");
		}
		if (quantity > MAX_QUANTITY) {
			throw new InvalidDeckCompositionException("Quantity must be at most " + MAX_QUANTITY);
		}

		// Validate section
		if (!this.isValidSection(section)) {
			throw new InvalidDeckCompositionException("Invalid section. Must be 'main', 'sideboard', or 'maybeboard'");
		}
		final String normalizedFinish = normalizeFinish(finish);

		if (!this.cardRepository.existsById(cardId)) {
			throw new CardNotFoundException(cardId);
		}

		requireExpectedVersion(deck, expectedVersion);

		// Check if card already exists in this section with this finish
		final Optional<CardInDeckEntity> existingCard = this.cardInDeckRepository
				.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, normalizedFinish);
		final CardInDeckEntity present = existingCard.orElse(null);
		final int mergedQuantity = present != null ? mergeQuantity(present.getQuantity(), quantity) : quantity;
		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(deck.getStatus());

		final List<CardInDeckEntity> currentRows = this.cardInDeckRepository.findByDeckId(deckId);
		final List<CardInDeckEntity> proposedRows = new ArrayList<>(currentRows.size() + 1);
		boolean replaced = false;
		for (final CardInDeckEntity row : currentRows) {
			if (row.getCardId().equals(cardId) && row.getSection().equals(section)
					&& normalizeFinish(row.getFinish()).equals(normalizedFinish)) {
				proposedRows.add(copyRow(row, mergedQuantity, section, normalizedFinish));
				replaced = true;
			} else {
				proposedRows.add(row);
			}
		}
		if (!replaced) {
			proposedRows.add(CardInDeckEntity.builder().cardId(cardId).deckId(deckId).quantity(quantity)
					.section(section).finish(normalizedFinish).build());
		}
		this.checkCopyLimit(deck, proposedRows, cardId, section);

		if (present != null) {
			present.setQuantity(mergedQuantity);
			this.cardInDeckRepository.save(present);
		} else {
			final CardInDeckEntity newCard = CardInDeckEntity.builder().cardId(cardId).deckId(deckId).quantity(quantity)
					.section(section).finish(normalizedFinish).build();
			this.cardInDeckRepository.save(newCard);
		}

		deck.setModified(LocalDateTime.now());
		markDraftAfterEdit(deck, wasDraft);
		incrementVersion(deck);
		this.applyCoverPolicy(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	@Transactional
	public Deck removeCard(Long deckId, Long cardId, int quantity, String section, String finish) {
		return this.removeCardWithValidation(deckId, cardId, quantity, section, finish).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation removeCardWithValidation(Long deckId, Long cardId, int quantity, String section,
			String finish) {
		return removeCardWithValidation(deckId, cardId, quantity, section, finish, null);
	}

	@Override
	@Transactional
	public DeckWithValidation removeCardWithValidation(Long deckId, Long cardId, int quantity, String section,
			String finish, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireEditableStatus(this.deckRepository.findStatusById(deckId).orElse(deck.getStatus()));

		if (quantity <= 0) {
			throw new InvalidDeckCompositionException("Quantity must be greater than 0");
		}

		// Validate section
		if (!this.isValidSection(section)) {
			throw new InvalidDeckCompositionException("Invalid section. Must be 'main', 'sideboard', or 'maybeboard'");
		}
		final String normalizedFinish = normalizeFinish(finish);

		requireExpectedVersion(deck, expectedVersion);

		// Check if card exists in this section with this finish
		final Optional<CardInDeckEntity> existingCard = this.cardInDeckRepository
				.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, normalizedFinish);

		if (existingCard.isEmpty()) {
			throw new InvalidDeckCompositionException("Card not found in deck section");
		}

		final CardInDeckEntity cardInDeck = existingCard.get();
		final int newQuantity = cardInDeck.getQuantity() - quantity;
		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(deck.getStatus());

		if (newQuantity <= 0) {
			// Delete only the row for this finish
			this.cardInDeckRepository.deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section,
					normalizedFinish);
			// A commander is a card_deck row; removing its last copy must not
			// leave a deck_commander reference pointing at an absent card.
			if (!this.cardInDeckRepository.existsByDeckIdAndCardId(deckId, cardId)) {
				this.deckCommanderRepository.deleteByDeckIdAndCardId(deckId, cardId);
			}
		} else {
			// Update the quantity
			cardInDeck.setQuantity(newQuantity);
			this.cardInDeckRepository.save(cardInDeck);
		}

		deck.setModified(LocalDateTime.now());
		markDraftAfterEdit(deck, wasDraft);
		incrementVersion(deck);
		this.applyCoverPolicy(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	@Transactional
	public Deck moveCard(Long deckId, Long cardId, String fromSection, String fromFinish, String toSection,
			String toFinish, Integer quantity) {
		return moveCardWithValidation(deckId, cardId, fromSection, fromFinish, toSection, toFinish, quantity, null)
			.deck();
	}

	@Override
	@Transactional
	public DeckWithValidation moveCardWithValidation(Long deckId, Long cardId, String fromSection, String fromFinish,
			String toSection, String toFinish, Integer quantity, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireEditable(deck);
		requireExpectedVersion(deck, expectedVersion);
		if (cardId == null) {
			throw new InvalidDeckCompositionException("Card id is required");
		}
		if (!this.isValidSection(fromSection) || !this.isValidSection(toSection)) {
			throw new InvalidDeckCompositionException("Invalid section. Must be 'main', 'sideboard', or 'maybeboard'");
		}
		final String normalizedFromFinish = normalizeFinish(fromFinish);
		final String normalizedToFinish = normalizeFinish(toFinish);
		if (fromSection.equals(toSection) && normalizedFromFinish.equals(normalizedToFinish)) {
			throw new InvalidDeckCompositionException("Source and destination rows are identical");
		}
		final CardInDeckEntity source = this.cardInDeckRepository
			.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, fromSection, normalizedFromFinish)
			.orElseThrow(() -> new InvalidDeckCompositionException("Card not found in deck section"));
		final int sourceQuantity = source.getQuantity();
		final int moveQuantity = quantity == null ? sourceQuantity : quantity;
		if (moveQuantity <= 0) {
			throw new InvalidDeckCompositionException("Quantity must be greater than 0");
		}
		if (moveQuantity > MAX_QUANTITY) {
			throw new InvalidDeckCompositionException("Quantity must be at most " + MAX_QUANTITY);
		}
		if (moveQuantity > sourceQuantity) {
			throw new InvalidDeckCompositionException("Quantity exceeds the source row quantity");
		}

		final Optional<CardInDeckEntity> destinationRow = this.cardInDeckRepository
			.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, toSection, normalizedToFinish);
		final CardInDeckEntity destination = destinationRow.orElse(null);
		final int destinationQuantity = destination != null
				? mergeQuantity(destination.getQuantity(), moveQuantity)
				: moveQuantity;
		final int remainingSource = sourceQuantity - moveQuantity;

		final List<CardInDeckEntity> currentRows = this.cardInDeckRepository.findByDeckId(deckId);
		final List<CardInDeckEntity> proposedRows = new ArrayList<>(currentRows.size() + 1);
		for (final CardInDeckEntity row : currentRows) {
			if (row.getId() != null && row.getId().equals(source.getId())) {
				if (remainingSource > 0) {
					proposedRows.add(copyRow(row, remainingSource, row.getSection(), row.getFinish()));
				}
				continue;
			}
			if (destination != null && row.getId() != null && row.getId().equals(destination.getId())) {
				proposedRows.add(copyRow(row, destinationQuantity, row.getSection(), row.getFinish()));
				continue;
			}
			proposedRows.add(row);
		}
		if (destination == null) {
			proposedRows.add(CardInDeckEntity.builder()
				.cardId(cardId)
				.deckId(deckId)
				.quantity(moveQuantity)
				.section(toSection)
				.finish(normalizedToFinish)
				.addedAt(source.getAddedAt())
				.build());
		}
		this.checkCopyLimit(deck, proposedRows, cardId, toSection);

		if (remainingSource > 0) {
			source.setQuantity(remainingSource);
			this.cardInDeckRepository.save(source);
		} else {
			this.cardInDeckRepository.deleteByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId,
					fromSection, normalizedFromFinish);
		}
		if (destination != null) {
			destination.setQuantity(destinationQuantity);
			this.cardInDeckRepository.save(destination);
		} else {
			this.cardInDeckRepository.save(CardInDeckEntity.builder()
				.cardId(cardId)
				.deckId(deckId)
				.quantity(moveQuantity)
				.section(toSection)
				.finish(normalizedToFinish)
				.addedAt(source.getAddedAt())
				.build());
		}
		this.cardInDeckRepository.flush();

		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(deck.getStatus());
		deck.setModified(LocalDateTime.now());
		markDraftAfterEdit(deck, wasDraft);
		incrementVersion(deck);
		this.applyCoverPolicy(deck);
		return this.buildDeckWithValidation(deck);
	}

	@Override
	@Transactional
	public Deck setCardQuantity(Long deckId, Long cardId, Integer quantity, String section, String finish) {
		return setCardQuantityWithValidation(deckId, cardId, quantity, section, finish, null).deck();
	}

	@Override
	@Transactional
	public DeckWithValidation setCardQuantityWithValidation(Long deckId, Long cardId, Integer quantity,
			String section, String finish, Long expectedVersion) {
		final DeckEntity deck = this.loadForWrite(deckId);
		requireEditable(deck);
		requireExpectedVersion(deck, expectedVersion);
		if (cardId == null) {
			throw new InvalidDeckCompositionException("Card id is required");
		}
		if (quantity == null || quantity < 1) {
			throw new InvalidDeckCompositionException("Quantity must be greater than 0");
		}
		if (quantity > MAX_QUANTITY) {
			throw new InvalidDeckCompositionException("Quantity must be at most " + MAX_QUANTITY);
		}
		if (!this.isValidSection(section)) {
			throw new InvalidDeckCompositionException("Invalid section. Must be 'main', 'sideboard', or 'maybeboard'");
		}
		final String normalizedFinish = normalizeFinish(finish);
		final CardInDeckEntity row = this.cardInDeckRepository
			.findByDeckIdAndCardIdAndSectionAndFinish(deckId, cardId, section, normalizedFinish)
			.orElseThrow(() -> new InvalidDeckCompositionException("Card not found in deck section"));

		final List<CardInDeckEntity> currentRows = this.cardInDeckRepository.findByDeckId(deckId);
		final List<CardInDeckEntity> proposedRows = new ArrayList<>(currentRows.size());
		for (final CardInDeckEntity current : currentRows) {
			if (current.getId() != null && current.getId().equals(row.getId())) {
				proposedRows.add(copyRow(current, quantity, current.getSection(), current.getFinish()));
			} else {
				proposedRows.add(current);
			}
		}
		this.checkCopyLimit(deck, proposedRows, cardId, section);

		row.setQuantity(quantity);
		this.cardInDeckRepository.save(row);
		this.cardInDeckRepository.flush();

		final boolean wasDraft = DeckStatus.DRAFT.getValue().equals(deck.getStatus());
		deck.setModified(LocalDateTime.now());
		markDraftAfterEdit(deck, wasDraft);
		incrementVersion(deck);
		this.applyCoverPolicy(deck);
		return this.buildDeckWithValidation(deck);
	}

	private void checkCopyLimit(DeckEntity deck, List<CardInDeckEntity> proposedRows, Long cardId, String section) {
		final Optional<DeckValidationService.CopyLimitViolation> violation = this.deckValidationService
			.checkCopyLimit(deck, proposedRows, cardId, section);
		if (violation != null && violation.isPresent()) {
			final DeckValidationService.CopyLimitViolation limit = violation.get();
			throw new DuplicateCardException(limit.cardName(), limit.currentQuantity(), limit.maxAllowed());
		}
	}

	private void checkCopyLimits(DeckEntity deck, List<CardInDeckEntity> proposedRows) {
		final Set<Long> affectedCardIds = proposedRows.stream()
			.filter(row -> "main".equals(row.getSection()) || "sideboard".equals(row.getSection()))
			.map(CardInDeckEntity::getCardId)
			.collect(Collectors.toSet());
		final Optional<DeckValidationService.CopyLimitViolation> violation = this.deckValidationService
			.checkCopyLimits(deck, proposedRows, affectedCardIds);
		if (violation != null && violation.isPresent()) {
			final DeckValidationService.CopyLimitViolation limit = violation.get();
			throw new DuplicateCardException(limit.cardName(), limit.currentQuantity(), limit.maxAllowed());
		}
	}

	private static CardInDeckEntity copyRow(CardInDeckEntity source, int quantity, String section, String finish) {
		return CardInDeckEntity.builder()
			.id(source.getId())
			.cardId(source.getCardId())
			.deckId(source.getDeckId())
			.quantity(quantity)
			.section(section)
			.finish(finish)
			.addedAt(source.getAddedAt())
			.build();
	}

	private static List<CardInDeckEntity> copyRows(Long deckId, List<Deck.CardInDeck> cards) {
		return cards.stream()
			.map(card -> CardInDeckEntity.builder()
				.cardId(card.getCardId())
				.deckId(deckId)
				.quantity(card.getQuantity())
				.section(card.getSection())
				.finish(card.getFinish())
				.build())
			.toList();
	}

	/**
	 * Replaces the deck contents when the payload includes them. A null list means
	 * the caller did not send deck_contents, so existing rows are preserved.
	 */
	private void replaceDeckCards(Long deckId, List<Deck.CardInDeck> cards) {
		if (cards == null) {
			return;
		}

		final Map<String, LocalDateTime> previousAddedAt = new HashMap<>();
		for (final CardInDeckEntity row : this.cardInDeckRepository.findByDeckId(deckId)) {
			previousAddedAt.putIfAbsent(row.getCardId() + ":" + row.getSection() + ":" + row.getFinish(),
					row.getAddedAt());
		}
		this.cardInDeckRepository.deleteByDeckId(deckId);

		for (final Deck.CardInDeck card : cards) {
			this.cardInDeckRepository.save(CardInDeckEntity.builder()
				.cardId(card.getCardId())
				.deckId(deckId)
				.quantity(card.getQuantity())
				.section(card.getSection())
				.finish(card.getFinish())
				.addedAt(previousAddedAt.get(card.getCardId() + ":" + card.getSection() + ":" + card.getFinish()))
				.build());
		}
	}

	/**
	 * Replaces the commander rows when the payload includes the field. A null
	 * list means the caller did not send commander_card_ids, so the current
	 * selection is preserved (same rule as deck_contents).
	 */
	private void replaceDeckCommanders(Long deckId, List<Long> commanderCardIds) {
		if (commanderCardIds == null) {
			return;
		}
		if (commanderCardIds.stream().anyMatch(Objects::isNull)) {
			throw new InvalidDeckCompositionException("Commander card ids must not be null");
		}

		final LinkedHashSet<Long> uniqueCardIds = new LinkedHashSet<>(commanderCardIds);
		this.deckCommanderRepository.deleteByDeckId(deckId);
		// Commanders use an assigned key: flushing the delete first keeps the
		// reinsertion of a kept commander from being merged into the deleted row.
		this.deckCommanderRepository.flush();
		for (final Long cardId : uniqueCardIds) {
			this.deckCommanderRepository.save(new DeckCommanderEntity(deckId, cardId));
		}
	}

	private List<Long> reconcileCommanderIds(Long deckId, List<Long> requestedCommanderIds,
			List<Deck.CardInDeck> replacementCards) {
		if (requestedCommanderIds != null && requestedCommanderIds.stream().anyMatch(Objects::isNull)) {
			throw new InvalidDeckCompositionException("Commander card ids must not be null");
		}
		final Set<Long> mainCardIds = replacementCards == null
				? this.cardInDeckRepository.findByDeckId(deckId).stream()
					.filter(row -> "main".equals(row.getSection()))
					.map(CardInDeckEntity::getCardId)
					.collect(Collectors.toSet())
				: replacementCards.stream()
					.filter(card -> "main".equals(card.getSection()))
					.map(Deck.CardInDeck::getCardId)
					.collect(Collectors.toSet());
		if (requestedCommanderIds != null) {
			this.requireCardsExist(requestedCommanderIds);
			for (final Long commanderCardId : requestedCommanderIds) {
				if (!mainCardIds.contains(commanderCardId)) {
					throw new InvalidDeckCompositionException("Commander card must be in the main deck");
				}
			}
			return requestedCommanderIds;
		}
		if (replacementCards == null) {
			return null;
		}
		return this.deckCommanderRepository.findByDeckId(deckId).stream()
			.map(DeckCommanderEntity::getCardId)
			.filter(mainCardIds::contains)
			.toList();
	}

	/**
	 * Validates card entries and merges duplicates of the same card and section.
	 */
	private List<Deck.CardInDeck> normalizeCards(Long deckId, List<Deck.CardInDeck> cards) {
		final Map<String, Deck.CardInDeck> merged = new LinkedHashMap<>();
		for (final Deck.CardInDeck card : cards) {
			final String section = card.getSection() != null ? card.getSection() : "main";
			if (!this.isValidSection(section)) {
				throw new InvalidDeckCompositionException(
						"Invalid section. Must be 'main', 'sideboard', or 'maybeboard'");
			}
			if (card.getCardId() == null) {
				throw new InvalidDeckCompositionException("Card id is required in deck contents");
			}
			if (card.getQuantity() <= 0) {
				throw new InvalidDeckCompositionException("Quantity must be greater than 0");
			}
			if (card.getQuantity() > MAX_QUANTITY) {
				throw new InvalidDeckCompositionException("Quantity must be at most " + MAX_QUANTITY);
			}
			final String finish = normalizeFinish(card.getFinish());

			final Deck.CardInDeck normalized = new Deck.CardInDeck(card.getId(), card.getCardId(), deckId,
					card.getQuantity(), section, finish);
			merged.merge(card.getCardId() + ":" + section + ":" + finish, normalized,
					(existing, duplicate) -> new Deck.CardInDeck(existing.getId(), existing.getCardId(),
							existing.getDeckId(), mergeQuantity(existing.getQuantity(), duplicate.getQuantity()),
							existing.getSection(), existing.getFinish()));
		}
		final List<Deck.CardInDeck> normalized = List.copyOf(merged.values());
		this.requireCardsExist(normalized.stream().map(Deck.CardInDeck::getCardId).toList());
		return normalized;
	}

	private void requireCardsExist(Iterable<Long> cardIds) {
		final LinkedHashSet<Long> requestedIds = new LinkedHashSet<>();
		cardIds.forEach(requestedIds::add);
		if (requestedIds.isEmpty()) {
			return;
		}
		final Set<Long> foundIds = this.cardRepository.findAllById(requestedIds).stream()
				.map(CardEntity::getId).collect(Collectors.toSet());
		for (final Long cardId : requestedIds) {
			if (!foundIds.contains(cardId)) {
				throw new CardNotFoundException(cardId);
			}
		}
	}

	private DeckContext loadContext(Long deckId) {
		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(deckId);
		return new DeckContext(rows, loadCards(rows), commanderCardIds(deckId));
	}

	private DeckWithValidation buildDeckWithValidation(DeckEntity entity) {
		final DeckContext context = this.loadContext(entity.getId());
		final DeckValidationResult validation = this.deckValidationService.evaluate(entity, context.rows(),
				context.cardsById(), context.commanderCardIds());
		return this.buildDeckWithValidation(entity, context, validation);
	}

	private DeckWithValidation buildDeckWithValidation(DeckEntity entity, DeckContext context,
			DeckValidationResult validation) {
		final Map<Long, SetEntity> setsById = loadSets(context.cardsById().values());
		final Deck deck = toDeckModel(entity, context.rows(), context.cardsById(), setsById,
				context.commanderCardIds());
		return new DeckWithValidation(deck, validation);
	}

	private static DeckValidationResult withStatus(DeckValidationResult validation, DeckStatus status) {
		return DeckValidationResult.builder()
			.deckId(validation.getDeckId())
			.status(status)
			.validationStatus(validation.getValidationStatus())
			.issues(validation.getIssues())
			.build();
	}

	private record DeckContext(List<CardInDeckEntity> rows, Map<Long, CardEntity> cardsById,
			List<Long> commanderCardIds) {
	}

	/**
	 * Builds the returned deck from the persisted row and its current card rows.
	 */
	private Deck buildDeckWithCards(DeckEntity entity) {
		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckId(entity.getId());
		final Map<Long, CardEntity> cardsById = loadCards(rows);
		final Map<Long, SetEntity> setsById = loadSets(cardsById.values());
		return toDeckModel(entity, rows, cardsById, setsById, commanderCardIds(entity.getId()));
	}

	private List<Long> commanderCardIds(Long deckId) {
		return this.deckCommanderRepository.findByDeckId(deckId)
			.stream()
			.map(DeckCommanderEntity::getCardId)
			.sorted()
			.toList();
	}

	private Deck toDeckModel(DeckEntity entity, List<CardInDeckEntity> rows, Map<Long, CardEntity> cardsById,
			Map<Long, SetEntity> setsById, List<Long> commanderCardIds) {
		final List<Deck.CardInDeck> cards = rows.stream()
			.map(row -> toCardInDeck(row, cardsById.get(row.getCardId()), setsById))
			.toList();
		final CardEntity coverCard = entity.getCoverCardId() != null ? cardsById.get(entity.getCoverCardId()) : null;
		return this.deckEntityMapper.toModel(entity)
			.toBuilder()
			.cards(cards)
			.commanderCardIds(commanderCardIds)
			.coverArtCropUrl(coverCard != null ? coverCard.getArtCropUrl() : null)
			.build();
	}

	/**
	 * Builds deck models attaching their card rows with a single extra query, so
	 * list endpoints stay free of N+1.
	 */
	private List<Deck> withCards(List<DeckEntity> entities) {
		if (entities.isEmpty()) {
			return List.of();
		}

		final List<Long> deckIds = entities.stream().map(DeckEntity::getId).toList();
		final List<CardInDeckEntity> rows = this.cardInDeckRepository.findByDeckIdIn(deckIds);
		final Map<Long, CardEntity> cardsById = loadCards(rows);
		final Map<Long, SetEntity> setsById = loadSets(cardsById.values());
		final Map<Long, List<Deck.CardInDeck>> cardsByDeck = rows.stream()
			.collect(Collectors.groupingBy(CardInDeckEntity::getDeckId,
					Collectors.mapping(row -> toCardInDeck(row, cardsById.get(row.getCardId()), setsById),
							Collectors.toList())));
		final Map<Long, List<Long>> commandersByDeck = this.deckCommanderRepository.findByDeckIdIn(deckIds)
			.stream()
			.collect(Collectors.groupingBy(DeckCommanderEntity::getDeckId,
					Collectors.mapping(DeckCommanderEntity::getCardId,
							Collectors.collectingAndThen(Collectors.toList(), ids -> ids.stream().sorted().toList()))));

		return entities.stream()
			.map(entity -> this.deckEntityMapper.toModel(entity).toBuilder()
				.cards(cardsByDeck.getOrDefault(entity.getId(), List.of()))
				.commanderCardIds(commandersByDeck.getOrDefault(entity.getId(), List.of()))
				.coverArtCropUrl(entity.getCoverCardId() != null
						&& cardsById.containsKey(entity.getCoverCardId())
								? cardsById.get(entity.getCoverCardId()).getArtCropUrl()
								: null)
				.build())
			.toList();
	}

	private Map<Long, CardEntity> loadCards(List<CardInDeckEntity> rows) {
		final Set<Long> cardIds = rows.stream().map(CardInDeckEntity::getCardId).collect(Collectors.toSet());
		if (cardIds.isEmpty()) {
			return Map.of();
		}
		return this.cardRepository.findAllById(cardIds).stream()
			.collect(Collectors.toMap(CardEntity::getId, card -> card, (first, duplicate) -> first));
	}

	private Map<Long, SetEntity> loadSets(Collection<CardEntity> cards) {
		final Set<Long> setIds = cards.stream()
			.map(CardEntity::getCardSetId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		if (setIds.isEmpty()) {
			return Map.of();
		}
		return this.setRepository.findAllById(setIds).stream()
			.collect(Collectors.toMap(SetEntity::getId, set -> set, (first, duplicate) -> first));
	}

	private Deck.CardInDeck toCardInDeck(CardInDeckEntity row, CardEntity card, Map<Long, SetEntity> setsById) {
		final SetEntity set = card != null && card.getCardSetId() != null ? setsById.get(card.getCardSetId()) : null;
		return Deck.CardInDeck.builder()
			.id(row.getId())
			.cardId(row.getCardId())
			.deckId(row.getDeckId())
			.quantity(row.getQuantity())
			.section(row.getSection())
			.finish(row.getFinish())
			.cardName(card != null ? card.getName() : null)
			.manaCost(card != null ? card.getManaCost() : null)
			.cmc(card != null ? card.getCmc() : null)
			.typeLine(card != null ? card.getTypeLine() : null)
			.cardType(card != null ? card.getCardType() : null)
			.rarity(card != null ? card.getRarity() : null)
			.power(card != null ? card.getPower() : null)
			.toughness(card != null ? card.getToughness() : null)
			.imageUrl(card != null ? card.getImageUrl() : null)
			.artCropUrl(card != null ? card.getArtCropUrl() : null)
			.layout(card != null ? card.getLayout() : null)
			.cardSetCode(set != null ? set.getCode() : null)
			.collectorNumber(card != null ? card.getCollectorNumber() : null)
			.copiesLimit(card != null ? card.getCopiesLimit() : null)
			.oracleId(card != null ? card.getOracleId() : null)
			.build();
	}

	/**
	 * Merges quantities without ever overflowing the stored int column.
	 */
	private static int mergeQuantity(int current, int extra) {
		final long merged = (long) current + extra;
		if (merged > MAX_QUANTITY) {
			throw new InvalidDeckCompositionException("Quantity must be at most " + MAX_QUANTITY);
		}
		return (int) merged;
	}

	/**
	 * Validates if the section is one of the allowed values
	 */
	private boolean isValidSection(String section) {
		return section != null
				&& (section.equals("main") || section.equals("sideboard") || section.equals("maybeboard"));
	}

	private static String normalizeFinish(String finish) {
		if (finish == null || finish.isBlank()) {
			return "nonfoil";
		}
		final String normalized = finish.trim().toLowerCase(Locale.ROOT);
		return switch (normalized) {
			case "nonfoil", "foil", "etched" -> normalized;
			default -> throw new InvalidDeckCompositionException(
					"Invalid finish. Must be 'nonfoil', 'foil' or 'etched'");
		};
	}

	/**
	 * Loads the managed deck with a row write lock so concurrent writes on the
	 * same deck serialize before version and content checks. The fallback keeps
	 * read-only test doubles and legacy callers working when only findById is
	 * available.
	 */
	private DeckEntity loadForWrite(Long deckId) {
		Optional<DeckEntity> locked = this.deckRepository.findByIdForUpdate(deckId);
		if (locked.isEmpty()) {
			locked = this.deckRepository.findById(deckId);
		}
		final DeckEntity deck = locked.orElseThrow(() -> new DeckNotFoundException(deckId));
		this.requireWrite(deck);
		return deck;
	}

	private void requireRead(DeckEntity deck) {
		this.deckAccessPolicy.requireRead(this.deckEntityMapper.toModel(deck),
				this.currentActorProvider.currentActorOrNull());
	}

	private void requireWrite(DeckEntity deck) {
		this.deckAccessPolicy.requireWrite(this.deckEntityMapper.toModel(deck),
				this.currentActorProvider.currentActorOrNull());
	}

	private boolean isReadable(DeckEntity deck, Actor actor) {
		return (DeckStatus.PUBLISHED.getValue().equals(deck.getStatus()) && Boolean.FALSE.equals(deck.getIsPrivate()))
				|| (actor != null && (actor.admin() || actor.userId().equals(deck.getUserId())));
	}

	private static void requireExpectedVersion(DeckEntity deck, Long expectedVersion) {
		if (expectedVersion == null) {
			return;
		}
		final Long current = deck.getVersion() != null ? deck.getVersion() : 1L;
		if (!current.equals(expectedVersion)) {
			throw new StaleDeckVersionException(deck.getId(), expectedVersion, current);
		}
	}

	private static void incrementVersion(DeckEntity deck) {
		final long current = deck.getVersion() != null ? deck.getVersion() : 1L;
		deck.setVersion(current + 1L);
	}

	/**
	 * Any content or presentation change returns the deck to draft and discards
	 * the previous review state so it cannot read as a rejection.
	 */
	private static void markDraftAfterEdit(DeckEntity deck, boolean wasDraft) {
		if (!wasDraft) {
			deck.setReviewNote(null);
			deck.setReviewedAt(null);
			deck.setReviewedBy(null);
		}
		deck.setStatus(DeckStatus.DRAFT.getValue());
		deck.setPublishedAt(null);
		deck.setSubmittedAt(null);
	}

	/**
	 * Published decks are immutable; duplicate them to make changes.
	 */
	private static void requireEditable(DeckEntity deck) {
		requireEditableStatus(deck.getStatus());
	}

	private static void requireEditableStatus(String status) {
		if (DeckStatus.PUBLISHED.getValue().equals(status)) {
			throw new InvalidDeckCompositionException("Published decks are read-only");
		}
	}

	/**
	 * Cover policy: a manual choice survives edits while the card stays in the
	 * deck; otherwise the cover is derived from the newest non-land main card,
	 * falling back to the oldest main card.
	 */
	private void applyCoverPolicy(DeckEntity deck) {
		if (deck.isCoverManual() && deck.getCoverCardId() != null
				&& this.cardInDeckRepository.existsByDeckIdAndCardId(deck.getId(), deck.getCoverCardId())) {
			return;
		}
		deck.setCoverManual(false);
		deck.setCoverCardId(this.resolveCover(deck.getId()));
	}

	/**
	 * Cover policy: the newest non-land main card, else the oldest main card.
	 */
	private Long resolveCover(Long deckId) {
		final List<Long> nonLand = this.cardInDeckRepository.findLatestNonLandMainCard(deckId);
		if (!nonLand.isEmpty()) {
			return nonLand.getFirst();
		}
		final List<Long> first = this.cardInDeckRepository.findFirstMainCard(deckId);
		return first.isEmpty() ? null : first.getFirst();
	}
}
