package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlInvalidContentException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlUnsupportedException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Archidekt Deck Adapter Tests")
class ArchidektDeckAdapterTest {

	private ArchidektDeckAdapter adapter;

	@BeforeEach
	void setUp() {
		this.adapter = new ArchidektDeckAdapter(new ObjectMapper());
	}

	@Test
	@DisplayName("Should resolve public and API Archidekt deck URLs")
	void shouldResolveFetchUri() {
		assertThat(this.adapter.resolveFetchUri(URI.create("https://archidekt.com/decks/12345/my-deck")))
			.isEqualTo(URI.create("https://archidekt.com/api/decks/12345/"));
		assertThat(this.adapter.resolveFetchUri(URI.create("https://www.archidekt.com/decks/9/")))
			.isEqualTo(URI.create("https://archidekt.com/api/decks/9/"));
		assertThat(this.adapter.resolveFetchUri(URI.create("https://archidekt.com/api/decks/7")))
			.isEqualTo(URI.create("https://archidekt.com/api/decks/7/"));
		assertThatThrownBy(() -> this.adapter.resolveFetchUri(URI.create("https://archidekt.com/collection/1")))
			.isInstanceOf(ImportUrlUnsupportedException.class);
		assertThatThrownBy(() -> this.adapter.resolveFetchUri(URI.create("mailto:someone@example.com")))
			.isInstanceOf(ImportUrlUnsupportedException.class);
		assertThatThrownBy(() -> this.adapter.resolveFetchUri(URI.create("https://archidekt.com/")))
			.isInstanceOf(ImportUrlUnsupportedException.class);
	}

	@Test
	@DisplayName("Should transform main, commander, companion, sideboard and maybeboard entries")
	void shouldTransformFixture() {
		final String payload = """
				{"cards":[
				  {"quantity":2,"card":{"name":"Bolt","edition":{"code":"TST","collectorNumber":"10"}},"categories":["Main"]},
				  {"quantity":1,"card":{"name":"Commander"},"categories":["Commander"]},
				  {"quantity":1,"card":{"name":"Companion"},"categories":["Companion"]},
				  {"quantity":1,"card":{"name":"Bear"},"categories":["Sideboard"],"finish":"foil"},
				  {"quantity":1,"card":{"name":"Maybe"},"categories":["Maybeboard"],"finish":"etched"},
				  {"quantity":1,"card":{"name":"Token"},"categories":["Tokens"]},
				  {"quantity":1,"card":{"name":"Singular token"},"categories":["Token"]},
				  {"quantity":1,"card":{"name":"Set only","setCode":"AAA"},"categories":[1," ","Main"," "],"category":" "},
				  {"quantity":1,"card":{"name":"Ignored custom"},"categories":["Custom"]}
				]}
				""";

		final String text = this.adapter.toImportText(payload);

		assertThat(text.split("\\R")).containsExactly(
			"Commander", "1 Commander",
			"Companion", "1 Companion",
			"Sideboard", "1 Bear *F*",
			"Maybeboard", "1 Maybe *E*",
			"Deck", "2 Bolt (TST) 10", "1 Set only", "1 Ignored custom");
	}

	@Test
	@DisplayName("Should support alternative names, categories as objects and foil/etched booleans")
	void shouldSupportAlternativeFixtureShapes() {
		final String payload = """
				{"cards":[
				  {"quantity":1,"card":{"cardName":"Alternate","setCode":"ABC","collectorNumber":"7"},"categories":[{"name":"Companion"}],"foil":true},
				  {"quantity":1,"card":{"oracleCard":{"name":"Oracle"},"set":{"code":"DEF"},"collector_number":"8"},"categories":["Commander"],"commander":true,"compa\u00f1ero":true,"etched":true},
				  {"quantity":1,"card":{"faceName":"Face"},"category":"Sideboard","foil":true},
				  {"quantity":1,"card":{"name":"Card foil","foil":true},"categories":["Maybeboard"]},
				  {"quantity":1,"card":{"name":"Custom","editionCode":"GHI","collector_number":"9"},"categories":["Custom"]},
				  {"quantity":1,"card":{"name":"Object category"},"categories":[{"name":"Main"},{}]},
				  {"quantity":1,"card":{"name":123,"cardName":"Text fallback"},"categories":[{"name":"Sideboard"}]}
				]}
				""";

		final String text = this.adapter.toImportText(payload);

		assertThat(text).contains("1 Alternate (ABC) 7 *F*", "1 Oracle (DEF) 8 *E*", "1 Face *F*",
			"1 Card foil *F*", "1 Object category", "1 Text fallback");
	}

	@Test
	@DisplayName("Should support companion flag, category object companion, and skip token objects")
	void shouldSupportBooleanFlagsAndTokenObjects() {
		final String payload = """
				{"cards":[
				  {"quantity":1,"card":{"name":"Flag Companion"},"categories":[],"companion":true},
				  {"quantity":1,"card":{"name":"Flag Commander"},"categories":[],"commander":true},
				  {"quantity":1,"card":{"name":"Token skip"},"categories":[{"name":"Tokens"}]},
				  {"quantity":1,"card":{"name":"Card Etched","etched":true},"categories":[]},
				  {"quantity":1,"card":{"name":"Spanish Companion"},"categories":["compa\u00f1ero"]},
				  {"quantity":1,"card":{"name":"Maybeboard alt"},"categories":["maybe"]}
				]}
				""";

		final String text = this.adapter.toImportText(payload);

		assertThat(text).contains("Companion", "Flag Companion", "Spanish Companion", "Commander", "Flag Commander",
			"Maybeboard", "Maybeboard alt");
		assertThat(text).contains("1 Card Etched *E*");
	}

	@Test
	@DisplayName("Should reject invalid Archidekt payloads with a stable content error")
	void shouldRejectInvalidPayloads() {
		for (final String payload : new String[]{null, "", "not-json", "null", "[]", "{}", "{\"cards\":[]}",
				"{\"cards\":{}}", "{\"cards\":[1]}", "{\"cards\":[{\"quantity\":1,\"card\":\"x\"}]}",
				"{\"cards\":[{\"quantity\":1}]}",
				"{\"cards\":[{\"card\":{\"name\":\"X\"}}]}",
				"{\"cards\":[{\"quantity\":\"1\",\"card\":{\"name\":\"X\"}}]}",
				"{\"cards\":[{\"quantity\":999999999999,\"card\":{\"name\":\"X\"}}]}",
				"{\"cards\":[{\"quantity\":0,\"card\":{\"name\":\"X\"}}]}",
				"{\"cards\":[{\"quantity\":1,\"card\":{\"name\":\" \"}}]}",
				"{\"cards\":[{\"quantity\":1,\"card\":{\"name\":1}}]}",
				"{\"cards\":[{\"quantity\":1,\"card\":{\"name\":\"X\"},\"categories\":[\"Tokens\"]}]}"}) {
			assertThatThrownBy(() -> this.adapter.toImportText(payload))
				.isInstanceOf(ImportUrlInvalidContentException.class);
		}
	}
}
