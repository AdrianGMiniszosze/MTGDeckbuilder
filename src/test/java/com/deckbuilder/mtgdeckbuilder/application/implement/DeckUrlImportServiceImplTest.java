package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckImportService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ForbiddenOperationException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlUnsupportedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidImportUrlException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.StaleDeckVersionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.external.ExternalDeckUrlFetcher;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import com.deckbuilder.mtgdeckbuilder.application.implement.DeckAccessPolicy;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deck URL Import Service Tests")
class DeckUrlImportServiceImplTest {

	@Mock
	private DeckRepository deckRepository;

	@Mock
	private DeckImportService deckImportService;

	@Mock
	private ExternalDeckUrlFetcher urlFetcher;

	@Mock
	private ArchidektDeckAdapter adapter;

	@Mock
	private CurrentActorProvider currentActorProvider;

	@Mock
	private DeckEntityMapper deckEntityMapper;

	@Spy
	private DeckAccessPolicy deckAccessPolicy;

	private ExternalImportProperties properties;
	private DeckUrlImportServiceImpl service;

	@BeforeEach
	void setUp() {
		this.properties = new ExternalImportProperties();
		lenient().when(this.currentActorProvider.requireActor()).thenReturn(new Actor(1L, "owner", false));
		lenient().when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(1L, "owner", false));
		lenient().when(this.deckEntityMapper.toModel(org.mockito.ArgumentMatchers.any(DeckEntity.class)))
				.thenAnswer(invocation -> {
					final DeckEntity source = invocation.getArgument(0);
					return Deck.builder().id(source.getId()).userId(source.getUserId())
							.status(com.deckbuilder.mtgdeckbuilder.model.DeckStatus.fromValue(source.getStatus()))
							.isPrivate(source.getIsPrivate()).build();
				});
		lenient().doNothing().when(this.deckAccessPolicy).requireWrite(org.mockito.ArgumentMatchers.any(Deck.class),
				org.mockito.ArgumentMatchers.any());
		this.service = new DeckUrlImportServiceImpl(this.deckRepository, this.deckImportService, this.urlFetcher,
				this.properties, this.adapter, this.currentActorProvider, this.deckEntityMapper,
				this.deckAccessPolicy);
	}

	@Test
	@DisplayName("Should deny URL import by a foreign actor before fetching a public deck")
	void shouldDenyForeignUrlImportAtServiceLayer() {
		final URI uri = URI.create("https://archidekt.com/decks/1/");
		final DeckEntity publicDeck = deck(1L, "published", 1L);
		publicDeck.setUserId(1L);
		publicDeck.setIsPrivate(false);
		when(this.urlFetcher.parseUrl("https://archidekt.com/decks/1/")).thenReturn(uri);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(publicDeck));
		when(this.currentActorProvider.currentActorOrNull()).thenReturn(new Actor(2L, "stranger", false));
		org.mockito.Mockito.doCallRealMethod().when(this.deckAccessPolicy)
				.requireWrite(org.mockito.ArgumentMatchers.any(Deck.class), org.mockito.ArgumentMatchers.any());

		assertThatThrownBy(() -> this.service.importFromUrl(1L, "https://archidekt.com/decks/1/",
				DeckImportMode.MERGE, false, null)).isInstanceOf(ForbiddenOperationException.class);
		verify(this.urlFetcher, never()).fetch(org.mockito.ArgumentMatchers.any());
	}

	@Test
	@DisplayName("Should reject malformed, unsupported and non-allowlisted hosts without fetching")
	void shouldRejectUrlsBeforeNetwork() {
		when(this.urlFetcher.parseUrl("https://moxfield.com/decks/1"))
			.thenReturn(URI.create("https://moxfield.com/decks/1"));
		assertThatThrownBy(() -> this.service.importFromUrl(1L, "https://moxfield.com/decks/1",
				DeckImportMode.MERGE, false, null)).isInstanceOf(ImportUrlUnsupportedException.class);

		when(this.urlFetcher.parseUrl("https://evil.example/deck"))
			.thenReturn(URI.create("https://evil.example/deck"));
		assertThatThrownBy(() -> this.service.importFromUrl(1L, "https://evil.example/deck",
				DeckImportMode.MERGE, false, null)).isInstanceOf(InvalidImportUrlException.class);
		verify(this.adapter, never()).resolveFetchUri(org.mockito.ArgumentMatchers.any());
		verify(this.urlFetcher, never()).fetch(org.mockito.ArgumentMatchers.any());
	}

	@Test
	@DisplayName("Should reject missing decks, published decks and stale versions before fetching")
	void shouldRejectDeckPreconditionsBeforeFetch() {
		final URI uri = URI.create("https://archidekt.com/decks/1/");
		when(this.urlFetcher.parseUrl("https://archidekt.com/decks/1/")).thenReturn(uri);
		when(this.deckRepository.findById(999L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> this.service.importFromUrl(999L, "https://archidekt.com/decks/1/",
				DeckImportMode.MERGE, false, null)).isInstanceOf(DeckNotFoundException.class);

		final DeckEntity published = deck(1L, "published", 1L);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(published));
		assertThatThrownBy(() -> this.service.importFromUrl(1L, "https://archidekt.com/decks/1/",
				DeckImportMode.MERGE, false, null)).isInstanceOf(InvalidDeckCompositionException.class);

		final DeckEntity draft = deck(2L, "draft", 2L);
		draft.setUserId(1L);
		when(this.deckRepository.findById(2L)).thenReturn(Optional.of(draft));
		assertThatThrownBy(() -> this.service.importFromUrl(2L, "https://archidekt.com/decks/1/",
				DeckImportMode.MERGE, false, 1L)).isInstanceOf(StaleDeckVersionException.class);
		verify(this.urlFetcher, never()).fetch(org.mockito.ArgumentMatchers.any());
	}

	@Test
	@DisplayName("Should fetch and adapt allowed URLs and delegate to the text import pipeline")
	void shouldImportFromAllowedUrl() {
		final URI parsed = URI.create("https://ARCHIDEKT.com/decks/1/");
		final URI api = URI.create("https://archidekt.com/api/decks/1/");
		final DeckEntity draft = deck(1L, "draft", 3L);
		when(this.urlFetcher.parseUrl("https://ARCHIDEKT.com/decks/1/")).thenReturn(parsed);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(draft));
		when(this.adapter.resolveFetchUri(parsed)).thenReturn(api);
		when(this.urlFetcher.fetch(api))
			.thenReturn(new ExternalDeckUrlFetcher.FetchedExternalResource(api, "{\"cards\":[]}"));
		when(this.adapter.toImportText("{\"cards\":[]}")).thenReturn("Deck\n1 Bolt\n");
		final DeckImportResult result = DeckImportResult.builder().dryRun(false)
			.summary(DeckImportSummary.builder().lines(1).resolved(1).build()).issues(List.of()).build();
		when(this.deckImportService.importDeck(1L, DeckImportMode.REPLACE, "Deck\n1 Bolt\n", false, 3L))
			.thenReturn(result);

		assertThat(this.service.importFromUrl(1L, "https://ARCHIDEKT.com/decks/1/", DeckImportMode.REPLACE,
				false, 3L)).isSameAs(result);
	}

	@Test
	@DisplayName("Should treat a missing stored version as version one")
	void shouldTreatNullStoredVersionAsOne() {
		final URI parsed = URI.create("https://archidekt.com/decks/1/");
		final URI api = URI.create("https://archidekt.com/api/decks/1/");
		final DeckEntity draft = deck(1L, "draft", null);
		when(this.urlFetcher.parseUrl("https://archidekt.com/decks/1/")).thenReturn(parsed);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(draft));
		when(this.adapter.resolveFetchUri(parsed)).thenReturn(api);
		when(this.urlFetcher.fetch(api))
			.thenReturn(new ExternalDeckUrlFetcher.FetchedExternalResource(api, "{}"));
		when(this.adapter.toImportText("{}")).thenReturn("1 Bolt");
		final DeckImportResult result = DeckImportResult.builder().dryRun(false)
			.summary(DeckImportSummary.builder().lines(1).resolved(1).build()).issues(List.of()).build();
		when(this.deckImportService.importDeck(1L, DeckImportMode.MERGE, "1 Bolt", false, 1L)).thenReturn(result);

		assertThat(this.service.importFromUrl(1L, "https://archidekt.com/decks/1/", DeckImportMode.MERGE,
				false, 1L)).isSameAs(result);
	}

	@Test
	@DisplayName("Should ignore stale If-Match for dry-run but still use version check for real imports")
	void shouldIgnoreVersionForDryRun() {
		final URI parsed = URI.create("https://archidekt.com/decks/1/");
		final URI api = URI.create("https://archidekt.com/api/decks/1/");
		final DeckEntity draft = deck(1L, "draft", 5L);
		when(this.urlFetcher.parseUrl("https://archidekt.com/decks/1/")).thenReturn(parsed);
		when(this.deckRepository.findById(1L)).thenReturn(Optional.of(draft));
		when(this.adapter.resolveFetchUri(parsed)).thenReturn(api);
		when(this.urlFetcher.fetch(api))
			.thenReturn(new ExternalDeckUrlFetcher.FetchedExternalResource(api, "{}"));
		when(this.adapter.toImportText("{}")).thenReturn("1 Bolt");
		final DeckImportResult result = DeckImportResult.builder().dryRun(true)
			.summary(DeckImportSummary.builder().lines(1).resolved(1).build()).issues(List.of()).build();
		when(this.deckImportService.importDeck(1L, DeckImportMode.MERGE, "1 Bolt", true, 1L)).thenReturn(result);

		assertThat(this.service.importFromUrl(1L, "https://archidekt.com/decks/1/", DeckImportMode.MERGE,
				true, 1L)).isSameAs(result);
	}

	private static DeckEntity deck(Long id, String status, Long version) {
		final DeckEntity deck = new DeckEntity();
		deck.setId(id);
		deck.setUserId(id);
		deck.setStatus(status);
		deck.setVersion(version);
		return deck;
	}
}
