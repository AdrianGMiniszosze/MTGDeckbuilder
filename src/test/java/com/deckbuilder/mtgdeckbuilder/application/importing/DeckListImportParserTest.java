package com.deckbuilder.mtgdeckbuilder.application.importing;

import com.deckbuilder.mtgdeckbuilder.model.DeckImportIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportSection;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Deck list import parser")
class DeckListImportParserTest {

	@Test
	@DisplayName("Parses English and Spanish headers, SB prefix, finishes and printings")
	void shouldParseSupportedSyntax() {
		final String text = """
				// exported from Arena
				Name: My Deck
				Commander
				1 Atraxa, Praetors' Voice (2XM) 199
				Deck
				4 Lightning Bolt (M10) 146
				2 Counterspell
				Sideboard
				SB: 3 Negate (M20) 69
				Maybeboard
				1 Sol Ring *F*
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(5);
		assertThat(result.ignored()).isEqualTo(2);
		assertThat(result.issues()).isEmpty();
		assertThat(result.lines()).extracting(DeckListImportParser.Line::section)
			.containsExactly(DeckImportSection.COMMANDER, DeckImportSection.MAIN, DeckImportSection.MAIN,
					DeckImportSection.SIDEBOARD, DeckImportSection.MAYBEBOARD);
		assertThat(result.lines()).extracting(DeckListImportParser.Line::quantity)
			.containsExactly(1, 4, 2, 3, 1);
		assertThat(result.lines()).extracting(DeckListImportParser.Line::name)
			.containsExactly("Atraxa, Praetors' Voice", "Lightning Bolt", "Counterspell", "Negate", "Sol Ring");
		assertThat(result.lines().getFirst().setCode()).isEqualTo("2XM");
		assertThat(result.lines().getFirst().collectorNumber()).isEqualTo("199");
		assertThat(result.lines().getLast().finish()).isEqualTo("foil");
		assertThat(result.lines().get(3).section()).isEqualTo(DeckImportSection.SIDEBOARD);
	}

	@Test
	@DisplayName("Reports malformed lines and quantity limits")
	void shouldReportInvalidLinesAndQuantities() {
		final String text = """
				Lightning Bolt
				0 Counterspell
				100 Negate
				4
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(4);
		assertThat(result.lines()).isEmpty();
		assertThat(result.issues()).extracting(issue -> issue.getCode())
			.containsExactly(DeckImportIssueCode.INVALID_LINE, DeckImportIssueCode.INVALID_QUANTITY,
					DeckImportIssueCode.QUANTITY_LIMIT, DeckImportIssueCode.INVALID_LINE);
	}

	@Test
	@DisplayName("Parses Companion and Compañero headers as a companion section")
	void shouldParseCompanionSections() {
		final String text = """
				COMPANION:
				1 Lurrus of the Dream-Den (IKO) 226
				Deck
				4 Lightning Bolt
				Compa\u00f1ero
				1 Obosh, the Preypiercer
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(3);
		assertThat(result.issues()).isEmpty();
		assertThat(result.lines()).extracting(DeckListImportParser.Line::section)
			.containsExactly(DeckImportSection.COMPANION, DeckImportSection.MAIN, DeckImportSection.COMPANION);
		assertThat(result.lines()).filteredOn(line -> line.section() == DeckImportSection.COMPANION)
			.extracting(DeckListImportParser.Line::name)
			.containsExactly("Lurrus of the Dream-Den", "Obosh, the Preypiercer");
	}

	@Test
	@DisplayName("Reports unsupported sections and ignores their card lines")
	void shouldReportUnsupportedSections() {
		final String text = """
				Attractions
				1 Lutri, the Spellchaser
				Deck
				4 Lightning Bolt
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(2);
		assertThat(result.lines()).hasSize(1);
		assertThat(result.lines().getFirst().section()).isEqualTo(DeckImportSection.MAIN);
		assertThat(result.issues()).extracting(issue -> issue.getCode())
			.containsExactly(DeckImportIssueCode.UNSUPPORTED_SECTION, DeckImportIssueCode.UNSUPPORTED_SECTION);
	}

	@Test
	@DisplayName("Normalizes headers with colons and ignores every metadata form")
	void shouldNormalizeHeadersAndMetadata() {
		final String text = """
				About
				Name
				about: exported list
				name: deck name
				Deck:
				1 Lightning Bolt
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(1);
		assertThat(result.ignored()).isEqualTo(4);
		assertThat(result.issues()).isEmpty();
		assertThat(result.lines().getFirst().section()).isEqualTo(DeckImportSection.MAIN);
	}

	@Test
	@DisplayName("Reports overflowing quantities and malformed card lines")
	void shouldReportOverflowingQuantityAndMalformedLine() {
		final String text = """
				99999999999999999999 Lightning Bolt
				Lightning Bolt
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(2);
		assertThat(result.lines()).isEmpty();
		assertThat(result.issues()).extracting(issue -> issue.getCode())
			.containsExactly(DeckImportIssueCode.INVALID_QUANTITY, DeckImportIssueCode.INVALID_LINE);
	}

	@Test
	@DisplayName("Ignores comments, metadata and blank lines")
	void shouldIgnoreNonCardLines() {
		final String text = """

				# comment
				About: imported list
				Name: Deck name
				4 Lightning Bolt
				""";

		final DeckListImportParser.ParseResult result = DeckListImportParser.parse(text);

		assertThat(result.cardLines()).isEqualTo(1);
		assertThat(result.ignored()).isEqualTo(3);
		assertThat(result.issues()).isEmpty();
	}
}
