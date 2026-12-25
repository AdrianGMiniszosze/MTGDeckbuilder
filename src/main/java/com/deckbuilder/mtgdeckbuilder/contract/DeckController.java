package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.DecksApi;
import com.deckbuilder.apigenerator.openapi.api.model.DeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CompleteDeckDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckSummaryListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckValidationDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardMoveRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCardQuantityRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCopyRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCompanionRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckCoverRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckFolderRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportUrlRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkCreatedDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckShareLinkRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckReviewRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.mtgdeckbuilder.application.DeckImportService;
import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckShareLinkService;
import com.deckbuilder.mtgdeckbuilder.application.DeckUrlImportService;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckImportMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.DeckValidationMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.ShareLinkMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Locale;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class DeckController implements DecksApi {
	private final DeckService deckService;
	private final DeckImportService deckImportService;
	private final DeckUrlImportService deckUrlImportService;
	private final DeckShareLinkService deckShareLinkService;
	private final DeckMapper deckMapper;
	private final DeckImportMapper deckImportMapper;
	private final DeckValidationMapper deckValidationMapper;
	private final ShareLinkMapper shareLinkMapper;
	private final CurrentActorProvider currentActorProvider;
	private final DeckAccessPolicy deckAccessPolicy;
	private final PaginationConfig paginationConfig;

	@Override
	public ResponseEntity<DeckListResponseDTO> listDecks(
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@RequestParam(name = "user_id", required = false) Integer userId,
			@RequestParam(name = "format", required = false) Integer format,
			@RequestParam(name = "status", required = false) String status,
			@RequestParam(name = "name", required = false) String name,
			@RequestParam(name = "has_issues", required = false) Boolean hasIssues,
			@RequestParam(name = "validation_status", required = false) String validationStatus) {
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int pageNumber = this.paginationConfig.validatePageNumber(pagenumber);
		final Long userIdValue = userId != null ? userId.longValue() : null;
		final Long formatIdValue = format != null ? format.longValue() : null;
		final DeckStatus parsedStatus = parseStatus(status);
		final ValidationStatus parsedValidationStatus = parseValidationStatus(validationStatus);
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final boolean filtered = (name != null && !name.isBlank()) || hasIssues != null
				|| parsedValidationStatus != null;
		final DeckListResult result = filtered
				? this.deckService.getAllPage(size, pageNumber, userIdValue, formatIdValue, parsedStatus, name,
						hasIssues, parsedValidationStatus, actor)
				: this.deckService.getAllPage(size, pageNumber, userIdValue, formatIdValue, parsedStatus, actor);
		return ResponseEntity.ok(DeckListResponseDTO.builder()
			.decks(this.deckMapper.toCompleteDecksDTO(result.getDecks()))
			.total_count(result.getTotalCount())
			.page_info(PaginationConfig.pageInfo(pageNumber, size, result.getTotalCount()))
			.build());
	}

	@Override
	public ResponseEntity<DeckSummaryListResponseDTO> listDeckSummaries(
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@RequestParam(name = "user_id", required = false) Integer userId,
			@RequestParam(name = "format", required = false) Integer format,
			@RequestParam(name = "status", required = false) String status,
			@RequestParam(name = "name", required = false) String name,
			@RequestParam(name = "has_issues", required = false) Boolean hasIssues,
			@RequestParam(name = "validation_status", required = false) String validationStatus,
			@RequestParam(name = "include_validation", required = false) Boolean includeValidation) {
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int pageNumber = this.paginationConfig.validatePageNumber(pagenumber);
		final Long userIdValue = userId != null ? userId.longValue() : null;
		final Long formatIdValue = format != null ? format.longValue() : null;
		final DeckStatus parsedStatus = parseStatus(status);
		final ValidationStatus parsedValidationStatus = parseValidationStatus(validationStatus);
		final boolean includeValidationValue = Boolean.TRUE.equals(includeValidation);
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final boolean filtered = (name != null && !name.isBlank()) || hasIssues != null
				|| parsedValidationStatus != null || includeValidationValue;
		final var result = filtered
				? this.deckService.getSummaryPage(size, pageNumber, userIdValue, formatIdValue, parsedStatus, name,
						hasIssues, parsedValidationStatus, includeValidationValue, actor)
				: this.deckService.getSummaryPage(size, pageNumber, userIdValue, formatIdValue, parsedStatus, actor);
		return ResponseEntity.ok(DeckSummaryListResponseDTO.builder()
			.decks(this.deckMapper.toDeckSummaryDTOs(result.getDecks()))
			.total_count(result.getTotalCount())
			.page_info(PaginationConfig.pageInfo(pageNumber, size, result.getTotalCount()))
			.build());
	}

	private static DeckStatus parseStatus(String status) {
		if (status == null) {
			return null;
		}
		return switch (status.toLowerCase(Locale.ROOT)) {
			case "draft" -> DeckStatus.DRAFT;
			case "pending_review" -> DeckStatus.PENDING_REVIEW;
			case "published" -> DeckStatus.PUBLISHED;
			default -> throw new InvalidDeckCompositionException(
					"Invalid status. Must be 'draft', 'pending_review' or 'published'");
		};
	}

	private static ValidationStatus parseValidationStatus(String value) {
		if (value == null) {
			return null;
		}
		return switch (value.toLowerCase(Locale.ROOT)) {
			case "legal" -> ValidationStatus.LEGAL;
			case "illegal" -> ValidationStatus.ILLEGAL;
			case "unknown" -> ValidationStatus.UNKNOWN;
			default -> throw new InvalidDeckCompositionException(
					"Invalid validation_status. Must be 'legal', 'illegal' or 'unknown'");
		};
	}

	@Override
	public ResponseEntity<CompleteDeckDTO> getDeckById(Integer id) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var result = this.deckService.findWithValidation(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireRead(result.deck(), actor);
		final boolean includeReviewNote = actor != null
				&& (actor.admin() || actor.userId().equals(result.deck().getUserId()));
		return ResponseEntity.ok(this.deckMapper.toCompleteDeckDTO(result.deck(), result.validation(),
				includeReviewNote));
	}

	@Override
	public ResponseEntity<DeckDTO> createDeck(@Valid DeckDTO deckDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var deck = this.deckMapper.toDeck(deckDTO).toBuilder().userId(actor.userId()).build();
		final var created = this.deckService.createWithValidation(deck);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(this.deckMapper.toDeckDTO(created.deck(), created.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> duplicateDeck(Integer id, DeckCopyRequestDTO deckCopyRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var source = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireRead(source, actor);
		final String name = deckCopyRequestDTO != null ? deckCopyRequestDTO.getDeck_name() : null;
		final var duplicate = this.deckService.duplicateWithValidation(id.longValue(), name, actor.userId());
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(this.deckMapper.toDeckDTO(duplicate.deck(), duplicate.validation()));
	}

	@Override
	public ResponseEntity<DeckImportResponseDTO> importDeck(Integer id,
			@Valid DeckImportRequestDTO deckImportRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var existing = this.deckService.findHeader(id.longValue())
			.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);

		final DeckImportMode mode = deckImportRequestDTO.getMode() == DeckImportRequestDTO.Mode.REPLACE
				? DeckImportMode.REPLACE
				: DeckImportMode.MERGE;
		final boolean dryRun = Boolean.TRUE.equals(deckImportRequestDTO.getDry_run());
		final DeckImportResult result = this.deckImportService.importDeck(id.longValue(), mode,
				deckImportRequestDTO.getText(), dryRun, currentExpectedVersion());
		return this.toImportResponse(result);
	}

	@Override
	public ResponseEntity<DeckImportResponseDTO> importDeckFromUrl(Integer id,
			@Valid @RequestBody DeckImportUrlRequestDTO deckImportUrlRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var existing = this.deckService.findHeader(id.longValue())
			.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final DeckImportMode mode = deckImportUrlRequestDTO.getMode() == DeckImportUrlRequestDTO.Mode.REPLACE
			? DeckImportMode.REPLACE
			: DeckImportMode.MERGE;
		final boolean dryRun = Boolean.TRUE.equals(deckImportUrlRequestDTO.getDry_run());
		final DeckImportResult result = this.deckUrlImportService.importFromUrl(id.longValue(),
				deckImportUrlRequestDTO.getUrl(), mode, dryRun, currentExpectedVersion());
		return this.toImportResponse(result);
	}

	private ResponseEntity<DeckImportResponseDTO> toImportResponse(DeckImportResult result) {
		final DeckImportResponseDTO base = this.deckImportMapper.toResponse(result);
		if (result.getDeck() == null) {
			return ResponseEntity.ok(base);
		}

		// Authorization above only lets the owner or an admin reach this point.
		return ResponseEntity.ok(DeckImportResponseDTO.builder()
			.dry_run(base.getDry_run())
			.summary(base.getSummary())
			.issues(base.getIssues())
			.deck(this.deckMapper.toCompleteDeckDTO(result.getDeck(), result.getValidation(), true))
			.build());
	}

	@Override
	public ResponseEntity<DeckShareLinkCreatedDTO> createDeckShareLink(Integer id,
			@Valid @RequestBody(required = false) DeckShareLinkRequestDTO deckShareLinkRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var existing = this.deckService.findHeader(id.longValue())
			.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final Integer expiresInDays = deckShareLinkRequestDTO != null
				? deckShareLinkRequestDTO.getExpires_in_days()
				: null;
		final var created = this.deckShareLinkService.create(id.longValue(), expiresInDays, actor);
		return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
			.body(this.shareLinkMapper.toCreatedDto(created));
	}

	@Override
	public ResponseEntity<DeckShareLinkListResponseDTO> listDeckShareLinks(Integer id) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var existing = this.deckService.findHeader(id.longValue())
			.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(this.shareLinkMapper.toListDto(this.deckShareLinkService.list(id.longValue())));
	}

	@Override
	public ResponseEntity<Void> revokeDeckShareLink(Integer id, Integer link_id) {
		final Actor actor = this.currentActorProvider.requireActor();
		final var existing = this.deckService.findHeader(id.longValue())
			.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		this.deckShareLinkService.revoke(id.longValue(), link_id.longValue(), actor);
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	@Override
	public ResponseEntity<DeckDTO> updateDeck(Integer id, @Valid DeckDTO deckDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);

		Deck deck = this.deckMapper.toDeck(deckDTO);
		// Omitted arrays preserve the stored rows; an explicit [] clears them.
		if (!DeckPayloadFields.wasSent(DeckPayloadFields.DECK_CONTENTS)) {
			deck = deck.toBuilder().cards(null).build();
		}
		if (!DeckPayloadFields.wasSent(DeckPayloadFields.COMMANDER_CARD_IDS)) {
			deck = deck.toBuilder().commanderCardIds(null).build();
		}
		final var updated = this.deckService.updateWithValidation(id.longValue(), deck, currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckValidationDTO> getDeckValidation(Integer id) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var result = this.deckService.findWithValidation(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireRead(result.deck(), actor);
		return ResponseEntity.ok(this.deckValidationMapper.toDto(result.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> submitDeck(Integer id) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final var submitted = this.deckService.submitForReviewWithValidation(id.longValue(), currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(submitted.deck(), submitted.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> reviewDeck(Integer id, @Valid DeckReviewRequestDTO deckReviewRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		this.deckAccessPolicy.requireAdmin(actor);
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		if (actor.userId().equals(existing.getUserId())) {
			throw new ForbiddenOperationException("You cannot review your own deck");
		}
		final DeckReviewDecision decision = deckReviewRequestDTO.getDecision() == DeckReviewRequestDTO.Decision.REJECT
			? DeckReviewDecision.REJECT
			: DeckReviewDecision.APPROVE;
		final String note = deckReviewRequestDTO.getNote();
		final var reviewed = this.deckService.reviewWithValidation(id.longValue(), decision, note, actor.userId(),
				currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(reviewed.deck(), reviewed.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> unpublishDeck(Integer id) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final var draft = this.deckService.unpublishWithValidation(id.longValue(), currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(draft.deck(), draft.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> addCardToDeck(Integer id, @Valid DeckCardRequestDTO deckCardRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final String section = deckCardRequestDTO.getSection() != null
				? deckCardRequestDTO.getSection().getValue()
				: "main";
		final String finish = deckCardRequestDTO.getFinish() != null
				? deckCardRequestDTO.getFinish().getValue()
				: null;
		final var updated = this.deckService.addCardWithValidation(id.longValue(),
				deckCardRequestDTO.getCard_id().longValue(), deckCardRequestDTO.getQuantity(), section, finish,
				currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> moveCardInDeck(Integer id, @Valid DeckCardMoveRequestDTO deckCardMoveRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final String fromSection = deckCardMoveRequestDTO.getFrom_section().getValue();
		final String fromFinish = deckCardMoveRequestDTO.getFrom_finish() != null
				? deckCardMoveRequestDTO.getFrom_finish().getValue()
				: null;
		final String toSection = deckCardMoveRequestDTO.getTo_section().getValue();
		final String toFinish = deckCardMoveRequestDTO.getTo_finish() != null
				? deckCardMoveRequestDTO.getTo_finish().getValue()
				: null;
		final var updated = this.deckService.moveCardWithValidation(id.longValue(),
				deckCardMoveRequestDTO.getCard_id().longValue(), fromSection, fromFinish, toSection, toFinish,
				deckCardMoveRequestDTO.getQuantity(), currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> setCardQuantity(Integer id, Integer card_id, String section, String finish,
			@Valid DeckCardQuantityRequestDTO deckCardQuantityRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final var updated = this.deckService.setCardQuantityWithValidation(id.longValue(), card_id.longValue(),
				deckCardQuantityRequestDTO.getQuantity(), section != null ? section : "main", finish,
				currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> removeCardFromDeck(Integer id, Integer card_id, Integer quantity, String section,
			@RequestParam(name = "finish", required = false) String finish) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		if (quantity == null) {
			throw new InvalidDeckCompositionException("Card quantity is required");
		}
		final var updated = this.deckService.removeCardWithValidation(id.longValue(), card_id.longValue(), quantity,
				section != null ? section : "main", finish, currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> moveDeckToFolder(Integer id, @Valid DeckFolderRequestDTO deckFolderRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final Long folderId = deckFolderRequestDTO != null && deckFolderRequestDTO.getFolder_id() != null
				? deckFolderRequestDTO.getFolder_id().longValue()
				: null;
		final var updated = this.deckService.moveToFolderWithValidation(id.longValue(), folderId,
				currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> setDeckCover(Integer id, @Valid DeckCoverRequestDTO deckCoverRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final Long cardId = deckCoverRequestDTO != null && deckCoverRequestDTO.getCard_id() != null
				? deckCoverRequestDTO.getCard_id().longValue()
				: null;
		final var updated = this.deckService.setCoverWithValidation(id.longValue(), cardId, currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<DeckDTO> setDeckCompanion(Integer id, @Valid DeckCompanionRequestDTO deckCompanionRequestDTO) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
			.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		final Long cardId = deckCompanionRequestDTO != null && deckCompanionRequestDTO.getCard_id() != null
				? deckCompanionRequestDTO.getCard_id().longValue()
				: null;
		final var updated = this.deckService.setCompanionWithValidation(id.longValue(), cardId,
				currentExpectedVersion());
		return ResponseEntity.ok(this.deckMapper.toDeckDTO(updated.deck(), updated.validation()));
	}

	@Override
	public ResponseEntity<Void> deleteDeck(Integer id) {
		final Actor actor = this.currentActorProvider.currentActorOrNull();
		final var existing = this.deckService.findHeader(id.longValue())
				.orElseThrow(() -> new DeckNotFoundException(id.longValue()));
		this.deckAccessPolicy.requireWrite(existing, actor);
		this.deckService.deleteById(id.longValue(), currentExpectedVersion());
		return ResponseEntity.noContent().build();
	}

	/**
	 * Optional If-Match header carrying the deck version, raw or quoted. Missing
	 * or "*" keeps legacy last-write-wins compatibility; anything else must be a
	 * positive integer and is checked inside the write transaction.
	 */
	static Long parseExpectedVersion(String header) {
		if (header == null || header.isBlank()) {
			return null;
		}
		String value = header.trim();
		if ("*".equals(value)) {
			return null;
		}
		if (value.startsWith("W/")) {
			value = value.substring(2);
		}
		if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
			value = value.substring(1, value.length() - 1);
		}
		try {
			final long parsed = Long.parseLong(value);
			if (parsed <= 0) {
				throw new InvalidDeckCompositionException("If-Match must be a positive deck version");
			}
			return parsed;
		} catch (NumberFormatException ex) {
			throw new InvalidDeckCompositionException("If-Match must be a positive deck version");
		}
	}

	private static Long currentExpectedVersion() {
		final RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
		if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {
			return null;
		}
		return parseExpectedVersion(servletAttributes.getRequest().getHeader("If-Match"));
	}
}
