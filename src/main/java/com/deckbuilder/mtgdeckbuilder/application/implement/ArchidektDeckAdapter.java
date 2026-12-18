package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlInvalidContentException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.ImportUrlUnsupportedException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts a public Archidekt deck payload into the canonical text accepted by
 * {@code DeckListImportParser}. No external network calls happen here.
 */
@Component
@RequiredArgsConstructor
public class ArchidektDeckAdapter {

	private static final Pattern API_PATH = Pattern.compile("^/api/decks/(\\d+)/?$");
	private static final Pattern PUBLIC_PATH = Pattern.compile("^/decks/(\\d+)(?:/.*)?$");
	private static final Set<String> TOKEN_CATEGORIES = Set.of("tokens", "token");
	private static final Set<String> COMMANDER_CATEGORIES = Set.of("commander", "comandante");
	private static final Set<String> COMPANION_CATEGORIES = Set.of("companion", "companero", "compa\u00f1ero");
	private static final Set<String> SIDEBOARD_CATEGORIES = Set.of("sideboard", "banquillo");
	private static final Set<String> MAYBE_CATEGORIES = Set.of("maybeboard", "maybe", "quiza");

	private final ObjectMapper objectMapper;

	public URI resolveFetchUri(URI input) {
		final String path = input.getPath() == null ? "" : input.getPath();
		final Matcher publicPath = PUBLIC_PATH.matcher(path);
		if (publicPath.matches()) {
			return URI.create("https://archidekt.com/api/decks/" + publicPath.group(1) + "/");
		}
		final Matcher apiPath = API_PATH.matcher(path);
		if (apiPath.matches()) {
			return URI.create("https://archidekt.com/api/decks/" + apiPath.group(1) + "/");
		}
		throw new ImportUrlUnsupportedException("Only public Archidekt deck URLs are supported");
	}

	public String toImportText(String payload) {
		if (payload == null || payload.isBlank()) {
			throw new ImportUrlInvalidContentException("Archidekt returned an empty deck");
		}
		final JsonNode root;
		try {
			root = this.objectMapper.readTree(payload);
		} catch (JsonProcessingException ex) {
			throw new ImportUrlInvalidContentException("Archidekt returned an invalid deck");
		}
		if (!root.isObject()) {
			throw new ImportUrlInvalidContentException("Archidekt returned an invalid deck");
		}
		final JsonNode cards = root.get("cards");
		if (cards == null || !cards.isArray() || cards.isEmpty()) {
			throw new ImportUrlInvalidContentException("Archidekt deck has no cards");
		}
		final List<String> commanders = new ArrayList<>();
		final List<String> companions = new ArrayList<>();
		final List<String> sideboard = new ArrayList<>();
		final List<String> maybeboard = new ArrayList<>();
		final List<String> main = new ArrayList<>();
		for (final JsonNode entry : cards) {
			if (!entry.isObject()) {
				throw new ImportUrlInvalidContentException("Archidekt returned an invalid card entry");
			}
			final JsonNode card = entry.get("card");
			if (card == null || !card.isObject()) {
				throw new ImportUrlInvalidContentException("Archidekt returned an invalid card entry");
			}
			final List<String> categories = categories(entry);
			if (containsAny(categories, TOKEN_CATEGORIES)) {
				continue;
			}
			final String line = formatLine(entry, card);
			if (containsAny(categories, COMMANDER_CATEGORIES)) {
				commanders.add(line);
			} else if (containsAny(categories, COMPANION_CATEGORIES)) {
				companions.add(line);
			} else if (containsAny(categories, SIDEBOARD_CATEGORIES)) {
				sideboard.add(line);
			} else if (containsAny(categories, MAYBE_CATEGORIES)) {
				maybeboard.add(line);
			} else {
				main.add(line);
			}
		}
		final StringBuilder text = new StringBuilder();
		appendSection(text, "Commander", commanders);
		appendSection(text, "Companion", companions);
		appendSection(text, "Sideboard", sideboard);
		appendSection(text, "Maybeboard", maybeboard);
		appendSection(text, "Deck", main);
		if (text.length() == 0) {
			throw new ImportUrlInvalidContentException("Archidekt deck has no importable cards");
		}
		return text.toString();
	}

	private static boolean containsAny(List<String> categories, Set<String> expected) {
		return categories.stream().anyMatch(expected::contains);
	}

	private static void appendSection(StringBuilder text, String header, List<String> lines) {
		if (lines.isEmpty()) {
			return;
		}
		text.append(header).append('\n');
		for (final String line : lines) {
			text.append(line).append('\n');
		}
	}

	private static List<String> categories(JsonNode entry) {
		final List<String> result = new ArrayList<>();
		final JsonNode categories = entry.get("categories");
		if (categories != null && categories.isArray()) {
			for (final JsonNode category : categories) {
				if (category.isTextual()) {
					addCategory(result, category.asText());
				} else if (category.isObject()) {
					addCategory(result, firstText(category, "name"));
				}
			}
		}
		addCategory(result, firstText(entry, "category"));
		if (entry.path("commander").asBoolean(false)) {
			result.add("commander");
		}
		if (entry.path("companion").asBoolean(false)) {
			result.add("companion");
		}
		return result;
	}

	private static void addCategory(List<String> result, String value) {
		if (value != null && !value.isBlank()) {
			result.add(value.trim().toLowerCase(Locale.ROOT));
		}
	}

	private static String formatLine(JsonNode entry, JsonNode card) {
		final JsonNode quantityNode = entry.get("quantity");
		if (quantityNode == null || !quantityNode.isIntegralNumber()
				|| !quantityNode.canConvertToInt() || quantityNode.asInt() < 1) {
			throw new ImportUrlInvalidContentException("Archidekt card quantity is invalid");
		}
		final int quantity = quantityNode.asInt();
		String name = firstText(card, "name", "cardName", "faceName");
		if (name == null) {
			name = firstText(card.path("oracleCard"), "name");
		}
		if (name == null) {
			throw new ImportUrlInvalidContentException("Archidekt card is missing its name");
		}
		name = name.replace('\r', ' ').replace('\n', ' ').trim();
		String setCode = firstText(card, "setCode", "set_code", "editionCode");
		if (setCode == null) {
			setCode = firstText(card.path("edition"), "code", "setCode", "set_code");
		}
		if (setCode == null) {
			setCode = firstText(card.path("set"), "code", "setCode", "set_code");
		}
		String collector = firstText(card, "collectorNumber", "collector_number");
		if (collector == null) {
			collector = firstText(card.path("edition"), "collectorNumber", "collector_number");
		}
		final String finish = finish(entry, card);
		final StringBuilder line = new StringBuilder();
		line.append(quantity).append(' ').append(name);
		if (setCode != null && collector != null) {
			line.append(" (").append(setCode.trim()).append(") ").append(collector.trim());
		}
		if ("foil".equals(finish)) {
			line.append(" *F*");
		} else if ("etched".equals(finish)) {
			line.append(" *E*");
		}
		return line.toString();
	}

	private static String finish(JsonNode entry, JsonNode card) {
		final String finish = firstText(entry, "finish");
		if (finish != null) {
			return finish.trim().toLowerCase(Locale.ROOT);
		}
		if (entry.path("foil").asBoolean(false) || card.path("foil").asBoolean(false)) {
			return "foil";
		}
		if (entry.path("etched").asBoolean(false) || card.path("etched").asBoolean(false)) {
			return "etched";
		}
		return "nonfoil";
	}

	private static String firstText(JsonNode node, String... fieldNames) {
		for (final String field : fieldNames) {
			final JsonNode value = node.get(field);
			if (value != null && value.isTextual()) {
				final String text = value.asText().trim();
				if (!text.isEmpty()) {
					return text;
				}
			}
		}
		return null;
	}
}
