package com.deckbuilder.mtgdeckbuilder.application.importing;

import com.deckbuilder.mtgdeckbuilder.model.DeckImportIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Arena/Moxfield-style deck lists without touching the database.
 * Section headers and comments are ignored; malformed card lines are reported
 * with their original line number.
 */
public final class DeckListImportParser {

	private static final Pattern CARD_LINE = Pattern.compile("^(\\d+)\\s+(.+)$");
	private static final Pattern FINISH = Pattern.compile("\\s+\\*([FE])\\*\\s*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PRINTING = Pattern.compile("\\s+\\(([^)]+)\\)\\s+(\\S+)\\s*$");

	private static final Set<String> COMMANDER_HEADERS = Set.of("commander", "comandante");
	private static final Set<String> COMPANION_HEADERS = Set.of("companion", "companions", "compa\u00f1ero",
			"companero");
	private static final Set<String> MAIN_HEADERS = Set.of("deck", "maindeck", "main", "principal", "mazo");
	private static final Set<String> SIDEBOARD_HEADERS = Set.of("sideboard", "banquillo");
	private static final Set<String> MAYBE_HEADERS = Set.of("maybeboard", "maybe", "quiza", "quizá");
	private static final Set<String> UNSUPPORTED_HEADERS = Set.of("attractions", "contraptions", "tokens", "stickers",
			"planes", "schemes", "vanguard");

	private DeckListImportParser() {
	}

	public static ParseResult parse(String text) {
		final List<Line> lines = new ArrayList<>();
		final List<DeckImportIssue> issues = new ArrayList<>();
		DeckImportSection section = DeckImportSection.MAIN;
		boolean unsupportedSection = false;
		int cardLines = 0;
		int ignored = 0;

		final String[] rawLines = text.split("\\R", -1);
		for (int index = 0; index < rawLines.length; index++) {
			final int lineNumber = index + 1;
			final String trimmed = rawLines[index].trim();
			if (trimmed.isEmpty()) {
				continue;
			}
			if (trimmed.startsWith("//") || trimmed.startsWith("#")) {
				ignored++;
				continue;
			}
			final String header = normalizeHeader(trimmed);
			if (isMetadata(header)) {
				ignored++;
				continue;
			}
			if (COMMANDER_HEADERS.contains(header)) {
				section = DeckImportSection.COMMANDER;
				unsupportedSection = false;
				continue;
			}
			if (COMPANION_HEADERS.contains(header)) {
				section = DeckImportSection.COMPANION;
				unsupportedSection = false;
				continue;
			}
			if (MAIN_HEADERS.contains(header)) {
				section = DeckImportSection.MAIN;
				unsupportedSection = false;
				continue;
			}
			if (SIDEBOARD_HEADERS.contains(header)) {
				section = DeckImportSection.SIDEBOARD;
				unsupportedSection = false;
				continue;
			}
			if (MAYBE_HEADERS.contains(header)) {
				section = DeckImportSection.MAYBEBOARD;
				unsupportedSection = false;
				continue;
			}
			if (UNSUPPORTED_HEADERS.contains(header)) {
				unsupportedSection = true;
				issues.add(issue(lineNumber, trimmed, DeckImportIssueCode.UNSUPPORTED_SECTION,
						"Section '" + trimmed + "' is not supported."));
				continue;
			}

			cardLines++;
			if (unsupportedSection) {
				issues.add(issue(lineNumber, trimmed, DeckImportIssueCode.UNSUPPORTED_SECTION,
						"Card is inside an unsupported section."));
				continue;
			}

			DeckImportSection lineSection = section;
			String cardLine = trimmed;
			if (cardLine.regionMatches(true, 0, "SB:", 0, 3)) {
				lineSection = DeckImportSection.SIDEBOARD;
				cardLine = cardLine.substring(3).trim();
			}

			final Matcher quantityMatcher = CARD_LINE.matcher(cardLine);
			if (!quantityMatcher.matches()) {
				issues.add(issue(lineNumber, trimmed, DeckImportIssueCode.INVALID_LINE,
						"Expected '<quantity> <card name>'."));
				continue;
			}
			final int quantity;
			try {
				quantity = Integer.parseInt(quantityMatcher.group(1));
			} catch (NumberFormatException ex) {
				issues.add(issue(lineNumber, trimmed, DeckImportIssueCode.INVALID_QUANTITY,
						"Quantity must be an integer between 1 and 99."));
				continue;
			}
			if (quantity < 1) {
				issues.add(issue(lineNumber, trimmed, DeckImportIssueCode.INVALID_QUANTITY,
						"Quantity must be at least 1."));
				continue;
			}
			if (quantity > 99) {
				issues.add(issue(lineNumber, trimmed, DeckImportIssueCode.QUANTITY_LIMIT,
						"Quantity must be at most 99 per line."));
				continue;
			}

			String remainder = quantityMatcher.group(2).trim();
			String finish = "nonfoil";
			final Matcher finishMatcher = FINISH.matcher(remainder);
			if (finishMatcher.find()) {
				finish = "F".equalsIgnoreCase(finishMatcher.group(1)) ? "foil" : "etched";
				remainder = remainder.substring(0, finishMatcher.start()).trim();
			}

			String setCode = null;
			String collectorNumber = null;
			final Matcher printingMatcher = PRINTING.matcher(remainder);
			if (printingMatcher.find()) {
				setCode = printingMatcher.group(1).trim();
				collectorNumber = printingMatcher.group(2).trim();
				remainder = remainder.substring(0, printingMatcher.start()).trim();
			}

			lines.add(new Line(lineNumber, trimmed, lineSection, quantity, remainder, setCode, collectorNumber, finish));
		}

		return new ParseResult(lines, issues, cardLines, ignored);
	}

	private static String normalizeHeader(String value) {
		String normalized = value.trim().toLowerCase(Locale.ROOT);
		while (normalized.endsWith(":")) {
			normalized = normalized.substring(0, normalized.length() - 1).trim();
		}
		return normalized;
	}

	private static boolean isMetadata(String header) {
		return header.equals("about") || header.equals("name") || header.startsWith("about:")
				|| header.startsWith("name:");
	}

	private static DeckImportIssue issue(int line, String text, DeckImportIssueCode code, String message) {
		return DeckImportIssue.builder().line(line).text(text).code(code).message(message).build();
	}

	public record Line(int line, String text, DeckImportSection section, int quantity, String name, String setCode,
			String collectorNumber, String finish) {
	}

	public record ParseResult(List<Line> lines, List<DeckImportIssue> issues, int cardLines, int ignored) {
	}
}
