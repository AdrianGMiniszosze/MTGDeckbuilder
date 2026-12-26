package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.application.DeckShareLinkService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckShareLinkRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidShareLinkDataException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ShareLinkNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckShareLinkEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckShareLinkEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.AuthEmailProperties;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ShareLinkProperties;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.CreatedShareLink;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.SharedDeck;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DeckShareLinkServiceImpl implements DeckShareLinkService {

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final int TOKEN_BYTES = 32;

	private final DeckShareLinkRepository shareLinkRepository;
	private final DeckRepository deckRepository;
	private final FormatRepository formatRepository;
	private final UserRepository userRepository;
	private final DeckShareLinkEntityMapper shareLinkEntityMapper;
	private final DeckService deckService;
	private final ShareLinkProperties shareLinkProperties;
	private final AuthEmailProperties emailProperties;
	private final CurrentActorProvider currentActorProvider;
	private final com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper deckEntityMapper;
	private final DeckAccessPolicy deckAccessPolicy;
	private final Clock clock;

	@Override
	@Transactional
	public CreatedShareLink create(Long deckId, Integer expiresInDays, Actor actor) {
		final DeckEntity deck = this.deckRepository.findById(deckId)
			.orElseThrow(() -> new DeckNotFoundException(deckId));
		final Actor currentActor = this.currentActorProvider.requireActor();
		this.requireDeckManagement(deck, currentActor);
		final int days = this.resolveTtlDays(expiresInDays);
		final LocalDateTime now = LocalDateTime.now(this.clock);
		final String rawToken = generateToken();
		final DeckShareLinkEntity entity = new DeckShareLinkEntity();
		entity.setDeckId(deck.getId());
		entity.setTokenHash(hash(rawToken));
		entity.setCreatedBy(currentActor.userId());
		entity.setCreatedAt(now);
		entity.setExpiresAt(now.plusDays(days));
		final DeckShareLinkEntity saved = this.shareLinkRepository.save(entity);
		final DeckShareLink link = this.toModel(saved, now);
		return new CreatedShareLink(link, rawToken, this.shareUrl(rawToken));
	}

	@Override
	@Transactional(readOnly = true)
	public List<DeckShareLink> list(Long deckId) {
		this.requireDeckManagement(deckId);
		final LocalDateTime now = LocalDateTime.now(this.clock);
		return this.shareLinkRepository.findByDeckIdOrderByCreatedAtDescIdDesc(deckId).stream()
			.map(entity -> this.toModel(entity, now))
			.toList();
	}

	@Override
	@Transactional
	public void revoke(Long deckId, Long linkId, Actor actor) {
		final Actor currentActor = this.currentActorProvider.requireActor();
		this.requireDeckManagement(deckId, currentActor);
		final DeckShareLinkEntity entity = this.shareLinkRepository.findByIdAndDeckId(linkId, deckId)
			.orElseThrow(ShareLinkNotFoundException::new);
		if (entity.getRevokedAt() == null) {
			final LocalDateTime now = LocalDateTime.now(this.clock);
			entity.setRevokedAt(now);
			entity.setRevokedBy(currentActor.userId());
			this.shareLinkRepository.save(entity);
		}
	}

	@Override
	@Transactional(readOnly = true)
	public SharedDeck readShared(String token) {
		final DeckShareLinkEntity link = this.requireActiveLink(token);
		final DeckService.DeckWithValidation result = this.deckService.findSharedWithValidation(link.getDeckId())
			.orElseThrow(ShareLinkNotFoundException::new);
		return this.toSharedDeck(result);
	}

	@Override
	@Transactional
	public DeckService.DeckWithValidation copyShared(String token, String deckName, Long ownerUserId) {
		final DeckShareLinkEntity link = this.requireActiveLink(token);
		final Actor actor = this.currentActorProvider.requireActor();
		return this.deckService.copySharedWithValidation(link.getDeckId(), deckName, actor.userId());
	}

	private void requireDeckManagement(Long deckId) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.requireDeckManagement(deckId, actor);
	}

	private void requireDeckManagement(Long deckId, Actor actor) {
		this.requireDeckManagement(this.deckRepository.findById(deckId)
				.orElseThrow(() -> new DeckNotFoundException(deckId)), actor);
	}

	private void requireDeckManagement(DeckEntity deck, Actor actor) {
		this.deckAccessPolicy.requireWrite(this.deckEntityMapper.toModel(deck), actor);
	}

	private DeckShareLinkEntity requireActiveLink(String rawToken) {
		if (rawToken == null || rawToken.isBlank() || rawToken.length() > 200) {
			throw new ShareLinkNotFoundException();
		}
		final LocalDateTime now = LocalDateTime.now(this.clock);
		final DeckShareLinkEntity link = this.shareLinkRepository.findByTokenHash(hash(rawToken))
			.orElseThrow(ShareLinkNotFoundException::new);
		if (link.getRevokedAt() != null || !link.getExpiresAt().isAfter(now)
				|| !this.deckRepository.existsById(link.getDeckId())) {
			throw new ShareLinkNotFoundException();
		}
		return link;
	}

	private SharedDeck toSharedDeck(DeckService.DeckWithValidation result) {
		final Deck deck = result.deck();
		final String formatName = deck.getFormatId() == null ? null : this.formatRepository.findById(deck.getFormatId())
			.map(FormatEntity::getName)
			.orElse(null);
		final String ownerUsername = deck.getUserId() == null ? null : this.userRepository.findById(deck.getUserId())
			.map(UserEntity::getUsername)
			.orElse(null);
		final DeckValidationResult validation = sanitizeValidation(result.validation());
		return SharedDeck.builder()
			.deckName(deck.getName())
			.description(deck.getDescription())
			.tournament(deck.getTournament())
			.formatId(deck.getFormatId())
			.formatName(formatName)
			.ownerUsername(ownerUsername)
			.coverCardId(deck.getCoverCardId())
			.coverArtCropUrl(deck.getCoverArtCropUrl())
			.commanderCardIds(deck.getCommanderCardIds() == null ? List.of() : deck.getCommanderCardIds())
			.companionCardId(deck.getCompanionCardId())
			.cards(deck.getCards() == null ? List.of() : deck.getCards())
			.validation(validation)
			.build();
	}

	private static DeckValidationResult sanitizeValidation(DeckValidationResult validation) {
		if (validation == null) {
			return null;
		}
		final List<DeckIssue> issues = validation.getIssues() == null ? List.of()
				: validation.getIssues().stream()
					.map(issue -> DeckIssue.builder()
						.severity(issue.getSeverity())
						.code(issue.getCode())
						.message(issue.getMessage())
						.cardId(issue.getCardId())
						.section(issue.getSection())
						.build())
					.toList();
		return DeckValidationResult.builder()
			.validationStatus(validation.getValidationStatus())
			.issues(issues)
			.build();
	}

	private int resolveTtlDays(Integer expiresInDays) {
		final int days = expiresInDays == null ? this.shareLinkProperties.getDefaultTtlDays() : expiresInDays;
		if (days < 1 || days > this.shareLinkProperties.getMaxTtlDays()) {
			throw new InvalidShareLinkDataException(
					"expires_in_days must be between 1 and " + this.shareLinkProperties.getMaxTtlDays());
		}
		return days;
	}

	private String shareUrl(String rawToken) {
		String base = this.shareLinkProperties.getShareBaseUrl();
		if (base == null || base.isBlank()) {
			base = this.emailProperties.getFrontendBaseUrl();
			if (base == null || base.isBlank()) {
				base = "http://localhost:3000";
			}
			base = base + "/shared/decks";
		}
		while (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return base + "/" + rawToken;
	}

	private DeckShareLink toModel(DeckShareLinkEntity entity, LocalDateTime now) {
		final DeckShareLink link = this.shareLinkEntityMapper.toModel(entity);
		link.setActive(entity.getRevokedAt() == null && entity.getExpiresAt().isAfter(now));
		return link;
	}

	private static String generateToken() {
		final byte[] bytes = new byte[TOKEN_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static String hash(String rawToken) {
		try {
			final MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 is unavailable", exception);
		}
	}
}
