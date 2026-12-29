package com.deckbuilder.mtgdeckbuilder.documentation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Documentation consistency tests")
class DocumentationV35ConsistencyTest {

	private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");

	private static final List<String> CARD_TAG_DOCS = List.of(
			"frontend/PLAN.md",
			"docs/PLAN_PAIRS.md",
			"docs/card-tags-golden-set-v0.2.md",
			"docs/backend-plan.md",
			"docs/CARD_TAGGING_PLAN.md");

	private static final List<Pattern> OBSOLETE_SEED_CLAIMS = List.of(
			Pattern.compile("(?i)no se ha sembrado\\s+(?:el\\s+)?vocabulario"),
			Pattern.compile("(?i)no hay\\s+(?:vocabulario|tags)\\s+sembrad(?:o|os)"),
			Pattern.compile("(?i)no (?:prueban|prueba) que haya tags sembrados"),
			Pattern.compile(
					"(?i)(?:plan de siembra|siembra|sembrar)[^.]{0,160}?(?:sin ejecutar|no ejecutad[oa]|todav[ií]a sin ejecutar)"),
			Pattern.compile(
					"(?i)(?:sin ejecutar|no ejecutad[oa])[^.]{0,160}?(?:plan de siembra|siembra|sembrar)"),
			Pattern.compile("(?i)vocabulario vac[ií]o"));

	@Test
	@DisplayName("Migration guides end their full Flyway range at the latest migration")
	void migrationGuidesReflectLatestMigration() throws IOException {
		final int latest = latestMigration();
		assertThat(latest).as("latest Flyway migration version").isGreaterThanOrEqualTo(35);

		final String dataImport = normalize(read("docs/DATA_IMPORT.md"));
		final List<Integer> dataImportRanges = rangeUpperBounds(dataImport,
				Pattern.compile("V1[`'\"]?\\s*[-–]\\s*[`'\"]?V(\\d+)"));
		assertThat(dataImportRanges).as("V1 ranges in docs/DATA_IMPORT.md").isNotEmpty().containsOnly(latest);
		assertThat(dataImport).as("docs/DATA_IMPORT.md full Flyway range")
			.containsPattern("V1[`'\"]?\\s*[-–]\\s*[`'\"]?V" + latest + "\\b");

		final String production = normalize(read("docs/PRODUCTION_READINESS.md"));
		final List<Integer> productionRanges = rangeUpperBounds(production,
				Pattern.compile("V1[`'\"]?\\s*[-–]\\s*[`'\"]?V(\\d+)"));
		assertThat(productionRanges).as("V1 ranges in docs/PRODUCTION_READINESS.md").isNotEmpty()
			.containsOnly(latest);

		final String preflight = read("docs/migration-preflight.sql");
		assertThat(preflight).as("docs/migration-preflight.sql range")
			.contains("V16-V" + latest);
		assertThat(preflight).as("docs/migration-preflight.sql postflight expectation")
			.contains("ends with V" + latest);
	}

	@Test
	@DisplayName("Card-tag plans reflect the V35 seed and keep the real gates open")
	void cardTagPlansReflectSeedAndOpenGates() throws IOException {
		for (final String file : CARD_TAG_DOCS) {
			final String normalized = normalize(read(file));
			assertThat(normalized).as("%s should mention V35", file).containsPattern("(?i)V35");
			assertThat(normalized).as("%s should state that the vocabulary is seeded", file)
				.containsPattern("(?i)(?:sembrad[oa]|siembra)");
			for (final Pattern obsolete : OBSOLETE_SEED_CLAIMS) {
				assertThat(obsolete.matcher(normalized).find())
					.as("%s must not contain obsolete seed claim matching %s", file, obsolete.pattern())
					.isFalse();
			}
			assertThat(normalized).as("%s should keep the provider/model gate open", file)
				.containsPattern("(?i)proveedor/modelo");
			assertThat(normalized).as("%s should keep pilot 3.3 pending", file)
				.containsPattern("(?i)piloto 3\\.3");
			assertThat(normalized).as("%s should keep phase 6 pending", file)
				.containsPattern("(?i)fase 6");
			assertThat(normalized).as("%s should state that no agent/LLM has run", file)
				.containsPattern(
						"(?i)no se ha ejecutado (?:un )?(?:agente/llm|agente|llm)|sin ejecutar (?:agente|llm|un agente)");
		}
	}

	private static int latestMigration() throws IOException {
		final Pattern migration = Pattern.compile("^V(\\d+)__.*\\.sql$");
		int latest = 0;
		try (Stream<Path> files = Files.list(MIGRATIONS)) {
			final List<Path> paths = files.toList();
			for (final Path path : paths) {
				final Matcher matcher = migration.matcher(path.getFileName().toString());
				if (matcher.matches()) {
					latest = Math.max(latest, Integer.parseInt(matcher.group(1)));
				}
			}
		}
		return latest;
	}

	private static List<Integer> rangeUpperBounds(String text, Pattern pattern) {
		final List<Integer> bounds = new ArrayList<>();
		final Matcher matcher = pattern.matcher(text);
		while (matcher.find()) {
			bounds.add(Integer.parseInt(matcher.group(1)));
		}
		return bounds;
	}

	private static String read(String relativePath) throws IOException {
		return Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
	}

	private static String normalize(String text) {
		return text.replaceAll("\\s+", " ");
	}
}
