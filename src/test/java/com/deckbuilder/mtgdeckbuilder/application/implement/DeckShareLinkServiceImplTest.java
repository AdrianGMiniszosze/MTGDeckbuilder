package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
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
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.CreatedShareLink;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckShareLink;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import com.deckbuilder.mtgdeckbuilder.model.IssueSeverity;
import com.deckbuilder.mtgdeckbuilder.model.SharedDeck;
import com.deckbuilder.mtgdeckbuilder.model.ValidationStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck Share Link Service Tests")
class DeckShareLinkServiceImplTest {

	private static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
	private static final Actor OWNER = new Actor(1L, "owner", false);

	@Mock
	private DeckShareLinkRepository shareLinkRepository;

	@Mock
	private DeckRepository deckRepository;

	@Mock
	private FormatRepository formatRepository;

	@Mock
	private UserRepository userRepository;

	@Mock
	private DeckService deckService;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@Mock
	private DeckEntityMapper deckEntityMapper;

	@Spy
	private DeckAccessPolicy deckAccessPolicy;

	private ShareLinkProperties properties;
	private AuthEmailProperties emailProperties;
	private DeckShareLinkServiceImpl service;

	@BeforeEach
	void setUp() {
		this.properties = new ShareLinkProperties();
		this.emailProperties = new AuthEmailProperties();
		this.emailProperties.setFrontendBaseUrl("https://app.example.com");
		lenient().when(this.currentActorProvider.requireActor()).thenReturn(OWNER);
		lenient().when(this.currentActorProvider.currentActorOrNull()).thenReturn(OWNER);
		lenient().when(this.deckRepository.findById(1L)).thenReturn(Optional.of(deck(1L)));
		lenient().when(this.deckEntityMapper.toModel(any(DeckEntity.class))).thenAnswer(invocation -> {
			final DeckEntity source = invocation.getArgument(0);
			return Deck.builder().id(source.getId()).userId(source.getUserId())
					.status(DeckStatus.fromValue(source.getStatus())).isPrivate(source.getIsPrivate()).build();
		});
		this.service = new DeckShareLinkServiceImpl(this.shareLinkRepository, this.deckRepository,
				this.formatRepository, this.userRepository, Mappers.getMapper(DeckShareLinkEntityMapper.class),
				this.deckService, this.properties, this.emailProperties, this.currentActorProvider,
				this.deckEntityMapper, this.deckAccessPolicy,
				Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	@DisplayName("Should deny a foreign actor creating a share link for a public deck")
	void shouldDenyForeignShareLinkCreationAtServiceLayer() {
		final DeckEntity publicDeck = deck(1L);
		publicDeck.setUserId(1L);
		publicDeck.setStatus("published");
		publicDeck.setIsPrivate(false);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(publicDeck));
		when(this.currentActorProvider.requireActor()).thenReturn(new Actor(2L, "stranger", false));

		assertThatThrownBy(() -> this.service.create(1L, null, OWNER))
				.isInstanceOf(ForbiddenOperationException.class);
		verify(this.shareLinkRepository, never()).save(any(DeckShareLinkEntity.class));
	}

	@Test
	@DisplayName("Should create a hashed token with default TTL and derive the share URL from the frontend base")
	void shouldCreateShareLinkWithDefaults() {
		final DeckEntity deck = deck(1L);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(deck));
		when(this.shareLinkRepository.save(any(DeckShareLinkEntity.class))).thenAnswer(invocation -> {
			final DeckShareLinkEntity entity = invocation.getArgument(0);
			entity.setId(5L);
			return entity;
		});

		final CreatedShareLink created = this.service.create(1L, null, OWNER);

		assertThat(created.token()).hasSize(43).matches("[A-Za-z0-9_-]+");
		assertThat(created.url()).isEqualTo("https://app.example.com/shared/decks/" + created.token());
		assertThat(created.link().getId()).isEqualTo(5L);
		assertThat(created.link().isActive()).isTrue();
		assertThat(created.link().getExpiresAt()).isEqualTo(LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC)).plusDays(30));
		final ArgumentCaptor<DeckShareLinkEntity> captor = ArgumentCaptor.forClass(DeckShareLinkEntity.class);
		verify(this.shareLinkRepository).save(captor.capture());
		assertThat(captor.getValue().getTokenHash()).isEqualTo(sha256(created.token()));
		assertThat(captor.getValue().getTokenHash()).isNotEqualTo(created.token());
		assertThat(captor.getValue().getCreatedBy()).isEqualTo(1L);
	}

	@Test
	@DisplayName("Should honour custom TTL and explicit share base URL")
	void shouldCreateShareLinkWithCustomTtlAndBaseUrl() {
		this.properties.setShareBaseUrl("https://share.example/base///");
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(deck(1L)));
		when(this.shareLinkRepository.save(any(DeckShareLinkEntity.class))).thenAnswer(invocation -> {
			final DeckShareLinkEntity entity = invocation.getArgument(0);
			entity.setId(6L);
			return entity;
		});

		final CreatedShareLink created = this.service.create(1L, 7, OWNER);

		assertThat(created.url()).isEqualTo("https://share.example/base/" + created.token());
		assertThat(created.link().getExpiresAt()).isEqualTo(LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC)).plusDays(7));
	}

	@Test
	@DisplayName("Should fall back to localhost share base and reject invalid TTL, missing deck")
	void shouldValidateCreateInputs() {
		this.properties.setShareBaseUrl(" ");
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(deck(1L)));
		when(this.shareLinkRepository.save(any(DeckShareLinkEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
		assertThat(this.service.create(1L, 1, OWNER).url()).startsWith("https://app.example.com/shared/decks/");
		this.emailProperties.setFrontendBaseUrl(" ");
		assertThat(this.service.create(1L, 1, OWNER).url()).startsWith("http://localhost:3000/shared/decks/");

		assertThatThrownBy(() -> this.service.create(1L, 0, OWNER))
			.isInstanceOf(InvalidShareLinkDataException.class);
		assertThatThrownBy(() -> this.service.create(1L, 366, OWNER))
			.isInstanceOf(InvalidShareLinkDataException.class);

		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.create(999L, null, OWNER)).isInstanceOf(DeckNotFoundException.class);
	}

	@Test
	@DisplayName("Should list metadata with active flags for active, expired and revoked links")
	void shouldListShareLinks() {
		final LocalDateTime now = LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC));
		final DeckShareLinkEntity active = entity(1L, "a".repeat(64), now, now.plusDays(1));
		final DeckShareLinkEntity expired = entity(2L, "b".repeat(64), now.minusDays(2), now.minusDays(1));
		final DeckShareLinkEntity revoked = entity(3L, "c".repeat(64), now.minusDays(1), now.plusDays(1));
		revoked.setRevokedAt(now);
		when(this.shareLinkRepository.findByDeckIdOrderByCreatedAtDescIdDesc(1L))
			.thenReturn(List.of(active, expired, revoked));

		final List<DeckShareLink> links = this.service.list(1L);

		assertThat(links).extracting(DeckShareLink::isActive).containsExactly(true, false, false);
		assertThat(links.get(1).getRevokedAt()).isNull();
	}

	@Test
	@DisplayName("Should revoke idempotently and reject missing or foreign links")
	void shouldRevokeShareLink() {
		final LocalDateTime now = LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC));
		final DeckShareLinkEntity active = entity(1L, "a".repeat(64), now.minusDays(1), now.plusDays(1));
		when(this.shareLinkRepository.findByIdAndDeckId(1L, 1L)).thenReturn(Optional.of(active));

		this.service.revoke(1L, 1L, OWNER);
		assertThat(active.getRevokedAt()).isEqualTo(now);
		assertThat(active.getRevokedBy()).isEqualTo(1L);
		verify(this.shareLinkRepository).save(active);

		this.service.revoke(1L, 1L, OWNER);
		verify(this.shareLinkRepository).save(active);

		when(this.shareLinkRepository.findByIdAndDeckId(2L, 1L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.revoke(1L, 2L, OWNER))
			.isInstanceOf(ShareLinkNotFoundException.class)
			.hasMessage("Share link not found");
	}

	@Test
	@DisplayName("Should return generic not-found for blank, unknown, revoked, expired and orphan links")
	void shouldRejectInactiveTokens() {
		assertThatThrownBy(() -> this.service.readShared(null)).isInstanceOf(ShareLinkNotFoundException.class);
		assertThatThrownBy(() -> this.service.readShared(" ")).isInstanceOf(ShareLinkNotFoundException.class);
		assertThatThrownBy(() -> this.service.readShared("x".repeat(201)))
			.isInstanceOf(ShareLinkNotFoundException.class);

		final LocalDateTime now = LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC));
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.readShared("unknown"))
			.isInstanceOf(ShareLinkNotFoundException.class);

		final DeckShareLinkEntity revoked = entity(1L, "a".repeat(64), now.minusHours(1), now.plusDays(1));
		revoked.setRevokedAt(now.minusMinutes(5));
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.of(revoked));
		assertThatThrownBy(() -> this.service.readShared("token"))
			.isInstanceOf(ShareLinkNotFoundException.class);

		final DeckShareLinkEntity expired = entity(1L, "b".repeat(64), now.minusDays(2), now);
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.of(expired));
		assertThatThrownBy(() -> this.service.readShared("token"))
			.isInstanceOf(ShareLinkNotFoundException.class);

		final DeckShareLinkEntity orphan = entity(999L, "c".repeat(64), now.minusHours(1), now.plusDays(1));
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.of(orphan));
		when(this.deckRepository.existsById(999L)).thenReturn(false);
		assertThatThrownBy(() -> this.service.readShared("token"))
			.isInstanceOf(ShareLinkNotFoundException.class);
	}

	@Test
	@DisplayName("Should build a sanitized shared deck view without internal row ids")
	void shouldReadSanitizedSharedDeck() {
		final LocalDateTime now = LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC));
		final DeckShareLinkEntity link = entity(1L, "a".repeat(64), now.minusHours(1), now.plusDays(1));
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.of(link));
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		final Deck.CardInDeck card = Deck.CardInDeck.builder().id(99L).cardId(7L).deckId(1L).quantity(4)
			.section("main").finish("foil").cardName("Bolt").build();
		final Deck deck = Deck.builder().id(1L).name("Shared").description("Desc").tournament("T").formatId(2L)
			.userId(3L).coverCardId(7L).coverArtCropUrl("https://art").commanderCardIds(List.of(8L))
			.companionCardId(9L).cards(List.of(card)).build();
		final DeckValidationResult validation = DeckValidationResult.builder().deckId(1L)
			.validationStatus(ValidationStatus.LEGAL)
			.issues(List.of(DeckIssue.builder().severity(IssueSeverity.WARNING).code(DeckIssueCode.LEGALITY_UNKNOWN)
				.message("unknown").cardId(7L).deckContentId(99L).section("main").build()))
			.build();
		when(this.deckService.findSharedWithValidation(1L))
			.thenReturn(Optional.of(new DeckService.DeckWithValidation(deck, validation)));
		when(this.formatRepository.findById(2L)).thenReturn(Optional.of(FormatEntity.builder().name("Casual").build()));
		final UserEntity user = new UserEntity();
		user.setUsername("owner");
		when(this.userRepository.findById(3L)).thenReturn(Optional.of(user));

		final SharedDeck shared = this.service.readShared("token");

		assertThat(shared.getDeckName()).isEqualTo("Shared");
		assertThat(shared.getFormatName()).isEqualTo("Casual");
		assertThat(shared.getOwnerUsername()).isEqualTo("owner");
		assertThat(shared.getCoverArtCropUrl()).isEqualTo("https://art");
		assertThat(shared.getCards()).containsExactly(card);
		assertThat(shared.getValidation().getIssues()).hasSize(1);
		assertThat(shared.getValidation().getIssues().getFirst().getDeckContentId()).isNull();
		assertThat(shared.getValidation().getIssues().getFirst().getCardId()).isEqualTo(7L);
	}

	@Test
	@DisplayName("Should tolerate missing format, owner, cards and validation in shared views")
	void shouldReadSharedDeckWithMissingRelations() {
		final LocalDateTime now = LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC));
		final DeckShareLinkEntity link = entity(1L, "a".repeat(64), now.minusHours(1), now.plusDays(1));
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.of(link));
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		final Deck deck = Deck.builder().id(1L).name("Minimal").build();
		final DeckValidationResult validation = DeckValidationResult.builder()
			.validationStatus(ValidationStatus.LEGAL).issues(null).build();
		when(this.deckService.findSharedWithValidation(1L))
			.thenReturn(Optional.of(new DeckService.DeckWithValidation(deck, validation)));

		final SharedDeck shared = this.service.readShared("token");

		assertThat(shared.getFormatName()).isNull();
		assertThat(shared.getOwnerUsername()).isNull();
		assertThat(shared.getCommanderCardIds()).isEmpty();
		assertThat(shared.getCards()).isEmpty();
		assertThat(shared.getValidation().getIssues()).isEmpty();

		final Deck deckWithIds = Deck.builder().id(1L).name("Missing relations").formatId(2L).userId(3L).build();
		when(this.deckService.findSharedWithValidation(1L))
			.thenReturn(Optional.of(new DeckService.DeckWithValidation(deckWithIds, null)));
		when(this.formatRepository.findById(2L)).thenReturn(Optional.empty());
		when(this.userRepository.findById(3L)).thenReturn(Optional.empty());
		final SharedDeck missing = this.service.readShared("token");
		assertThat(missing.getFormatName()).isNull();
		assertThat(missing.getOwnerUsername()).isNull();
		assertThat(missing.getValidation()).isNull();

		when(this.deckService.findSharedWithValidation(1L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.readShared("token"))
			.isInstanceOf(ShareLinkNotFoundException.class);
	}

	@Test
	@DisplayName("Should copy shared decks only while the token is active")
	void shouldCopySharedDeck() {
		final LocalDateTime now = LocalDateTime.now(Clock.fixed(NOW, ZoneOffset.UTC));
		final DeckShareLinkEntity link = entity(1L, "a".repeat(64), now.minusHours(1), now.plusDays(1));
		when(this.shareLinkRepository.findByTokenHash(anyString())).thenReturn(Optional.of(link));
		when(this.deckRepository.existsById(1L)).thenReturn(true);
		final DeckService.DeckWithValidation copy = new DeckService.DeckWithValidation(
			Deck.builder().id(9L).name("Copy of Shared").build(), null);
		when(this.deckService.copySharedWithValidation(1L, "Copy", 1L)).thenReturn(copy);

		assertThat(this.service.copyShared("token", "Copy", 55L)).isSameAs(copy);

		link.setRevokedAt(now);
		assertThatThrownBy(() -> this.service.copyShared("token", "Copy", 55L))
			.isInstanceOf(ShareLinkNotFoundException.class);
		verify(this.deckService, org.mockito.Mockito.times(1)).copySharedWithValidation(1L, "Copy", 1L);
	}

	private static DeckEntity deck(Long id) {
		final DeckEntity deck = new DeckEntity();
		deck.setId(id);
		deck.setUserId(1L);
		deck.setName("Deck");
		deck.setStatus("draft");
		deck.setIsPrivate(true);
		return deck;
	}

	private static DeckShareLinkEntity entity(Long deckId, String hash, LocalDateTime createdAt,
			LocalDateTime expiresAt) {
		final DeckShareLinkEntity entity = new DeckShareLinkEntity();
		entity.setId(1L);
		entity.setDeckId(deckId);
		entity.setTokenHash(hash);
		entity.setCreatedBy(1L);
		entity.setCreatedAt(createdAt);
		entity.setExpiresAt(expiresAt);
		return entity;
	}

	private static String sha256(String value) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
				.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}
}
