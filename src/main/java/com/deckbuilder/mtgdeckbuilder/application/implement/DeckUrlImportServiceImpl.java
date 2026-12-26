package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.DeckImportService;
import com.deckbuilder.mtgdeckbuilder.application.DeckUrlImportService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlUnsupportedException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidImportUrlException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.StaleDeckVersionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.external.ExternalDeckUrlFetcher;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.DeckEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.ExternalImportProperties;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportMode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class DeckUrlImportServiceImpl implements DeckUrlImportService {

	private final DeckRepository deckRepository;
	private final DeckImportService deckImportService;
	private final ExternalDeckUrlFetcher urlFetcher;
	private final ExternalImportProperties importProperties;
	private final ArchidektDeckAdapter archidektDeckAdapter;
	private final CurrentActorProvider currentActorProvider;
	private final DeckEntityMapper deckEntityMapper;
	private final DeckAccessPolicy deckAccessPolicy;

	@Override
	public DeckImportResult importFromUrl(Long deckId, String url, DeckImportMode mode, boolean dryRun,
			Long expectedVersion) {
		final URI parsed = this.urlFetcher.parseUrl(url);
		final String host = parsed.getHost().toLowerCase(Locale.ROOT);
		if (ExternalDeckUrlFetcher.isKnownUnsupportedHost(host)) {
			throw new ImportUrlUnsupportedException(
					"This source is not supported; paste the deck list in the text importer");
		}
		if (!this.importProperties.isAllowedHost(host)) {
			throw new InvalidImportUrlException("Import URL host is not allowed");
		}
		// Reject stale versions and published decks before touching the network.
		final DeckEntity deck = this.deckRepository.findById(deckId)
			.orElseThrow(() -> new DeckNotFoundException(deckId));
		this.deckAccessPolicy.requireWrite(this.deckEntityMapper.toModel(deck),
				this.currentActorProvider.currentActorOrNull());
		this.requireEditable(deck);
		if (!dryRun && expectedVersion != null) {
			final Long current = deck.getVersion() != null ? deck.getVersion() : 1L;
			if (!current.equals(expectedVersion)) {
				throw new StaleDeckVersionException(deck.getId(), expectedVersion, current);
			}
		}
		final URI fetchUri = this.archidektDeckAdapter.resolveFetchUri(parsed);
		final ExternalDeckUrlFetcher.FetchedExternalResource fetched = this.urlFetcher.fetch(fetchUri);
		final String text = this.archidektDeckAdapter.toImportText(fetched.body());
		return this.deckImportService.importDeck(deckId, mode, text, dryRun, expectedVersion);
	}

	private void requireEditable(DeckEntity deck) {
		if (DeckStatus.PUBLISHED.getValue().equals(deck.getStatus())) {
			throw new InvalidDeckCompositionException("Published decks are read-only");
		}
	}
}
