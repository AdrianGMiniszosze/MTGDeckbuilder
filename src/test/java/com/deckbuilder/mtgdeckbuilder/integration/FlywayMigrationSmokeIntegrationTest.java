package com.deckbuilder.mtgdeckbuilder.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that a completely empty database can be provisioned by Flyway alone
 * through V35 (baseline, format seed, validation/commander/import/rulings,
 * auth tokens/rate limits/account actions, collection, email change, card
 * metadata, folders/covers/order, finish, manual cover, review/notifications,
 * published-public, quantity cap, pending-email normalization, deck version,
 * private share links, canonical card tags, versioned Tagger evidence, card
 * tagging pipeline, compact card color identity, search trigram indexes,
 * auth email outbox, underscore card tag keys, tagging batch checkpoints and
 * the deterministic v0.2 canonical tag vocabulary seed) and that the resulting
 * schema keeps data shape while format policy lives in Java.
 */
class FlywayMigrationSmokeIntegrationTest {

    @Test
    void appliesBaselineAndSeedToAnEmptyDatabase() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV8 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("8"))
                    .load();

            var result = throughV8.migrate();

            assertThat(result.migrationsExecuted).isEqualTo(8);
            assertThat(throughV8.info().applied())
                    .extracting(migration -> migration.getVersion().getVersion())
                    .containsExactly("1", "2", "3", "4", "5", "6", "7", "8");

            final long legacyUserId;
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                legacyUserId = insertUser(connection);
            }

            final Flyway flyway = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(27);
            assertThat(flyway.info().applied())
                    .extracting(migration -> migration.getVersion().getVersion())
                    .containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14",
                            "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "26", "27", "28",
                            "29", "30", "31", "32", "33", "34", "35");

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(),
                    postgres.getUsername(),
                    postgres.getPassword())) {
                assertCoreTablesExist(connection);
                assertCanonicalColumns(connection);
                assertLegacyColumnsAreGone(connection);
                assertThat(hasIndex(connection, "uq_users_email_lower")).isTrue();
                assertThat(hasIndex(connection, "uq_users_username_lower")).isTrue();
                assertThat(hasIndex(connection, "idx_cards_text_trgm")).isTrue();
                assertThat(hasIndex(connection, "idx_decks_name_trgm")).isTrue();
                assertSeedFormats(connection);
                assertImportSupport(connection);
                assertThat(readNullableTimestamp(connection,
                        "SELECT email_verified_at FROM users WHERE id = " + legacyUserId)).isNotNull();

                long standardFormatId = formatId(connection, "Standard");

                assertDeckStateConstraints(connection, standardFormatId, legacyUserId);
                assertCardDeckIntegrity(connection, standardFormatId, legacyUserId);
                assertDeckCommanderIntegrity(connection, standardFormatId, legacyUserId);
                assertCollectionIntegrity(connection, legacyUserId);
                assertShareLinkIntegrity(connection, standardFormatId, legacyUserId);
                assertCanonicalCardTagSchema(connection);
                assertSeededCanonicalVocabulary(connection);
                assertTaggerEvidenceSchema(connection);
                assertTaggingPipelineSchema(connection);
                assertLargeSearchPlansUseTrigramIndexes(connection, legacyUserId, formatId(connection, "Standard"));
            }
        }
    }

    @Test
    void seedsApprovedVocabularyOnEmptyDatabase() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            final Flyway flyway = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(35);
            assertThat(flyway.info().applied())
                    .extracting(migration -> migration.getVersion().getVersion())
                    .hasSize(35)
                    .contains("35");

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertSeededCanonicalVocabulary(connection);
            }
        }
    }

    @Test
    void keepsExistingIdenticalSeedRowAndReusesItsId() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV34 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("34"))
                    .load();
            assertThat(throughV34.migrate().migrationsExecuted).isEqualTo(34);

            final CanonicalVocabularySeedFixture.Entry existing = seedEntry("draw_cards");
            final UUID existingId = UUID.randomUUID();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                    PreparedStatement statement = connection.prepareStatement("""
                            INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility,
                                                           status, merged_into_id, version, created_by, updated_by,
                                                           created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, 'public', 'active', NULL, 1, 'seed-test', 'seed-test',
                                    now(), now())
                            """)) {
                statement.setObject(1, existingId);
                statement.setString(2, existing.key());
                statement.setString(3, existing.label());
                statement.setString(4, existing.definition());
                statement.setString(5, existing.family());
                statement.executeUpdate();
            }

            Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertSeededCanonicalVocabulary(connection);
                assertThat(readString(connection,
                        "SELECT id::text FROM canonical_card_tags WHERE tag_key = 'draw_cards'"))
                        .isEqualTo(existingId.toString());
                assertThat(readString(connection, """
                        SELECT tag_id::text FROM canonical_card_tag_keys
                        WHERE alias_key = 'draw_cards' AND key_type = 'primary'
                        """)).isEqualTo(existingId.toString());
            }
        }
    }

    @Test
    void abortsV35AtomicallyWhenApprovedKeyAliasesAnotherTagAndPreflightDetectsIt() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV34 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("34"))
                    .load();
            assertThat(throughV34.migrate().migrationsExecuted).isEqualTo(34);

            final UUID customTagId = UUID.randomUUID();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                execute(connection, """
                        INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility,
                                                       status, merged_into_id, version, created_by, updated_by,
                                                       created_at, updated_at)
                        VALUES ('%s', 'custom_tag', 'Custom tag', 'Custom definition.', 'effect', 'public',
                                'active', NULL, 1, 'test', 'test', now(), now())
                        """.formatted(customTagId));
                execute(connection, """
                        INSERT INTO canonical_card_tag_keys(alias_key, tag_id, key_type, created_by)
                        VALUES ('custom_tag', '%s', 'primary', 'test'),
                               ('mana_ramp', '%s', 'alias', 'test')
                        """.formatted(customTagId, customTagId));

                assertThat(preflightRows(connection, "conflict_type", "key_without_matching_tag"))
                        .anySatisfy(row -> {
                            assertThat(row.get("tag_key")).isEqualTo("mana_ramp");
                            assertThat(row.get("key_tag_id").toString()).isEqualTo(customTagId.toString());
                        });
                final List<Map<String, Object>> unhealthy = preflightRows(connection, "tag_key", "mana_ramp")
                        .stream()
                        .filter(row -> row.containsKey("has_matching_primary_key"))
                        .toList();
                assertThat(unhealthy).singleElement().satisfies(row -> {
                    assertThat(row.get("tag_exists")).isEqualTo(false);
                    assertThat(row.get("has_matching_primary_key")).isEqualTo(false);
                    assertThat(row.get("conflicting_key")).isEqualTo(true);
                });
            }

            final Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThatThrownBy(latest::migrate)
                    .hasMessageContaining("V35 canonical card tag key registry conflict for key(s):")
                    .hasMessageContaining("mana_ramp");

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(countRows(connection, "canonical_card_tags")).isEqualTo(1);
                assertThat(countRows(connection, "canonical_card_tags WHERE tag_key = 'mana_ramp'")).isZero();
                assertThat(countRows(connection, "canonical_card_tag_keys")).isEqualTo(2);
                assertThat(readString(connection, """
                        SELECT tag_id::text FROM canonical_card_tag_keys WHERE alias_key = 'mana_ramp'
                        """)).isEqualTo(customTagId.toString());
                assertThat(countRows(connection, """
                        canonical_card_tag_keys WHERE alias_key = 'mana_ramp' AND key_type = 'primary'
                        """)).isZero();
                assertThat(readString(connection, """
                        SELECT version FROM flyway_schema_history
                        ORDER BY installed_rank DESC LIMIT 1
                        """)).isEqualTo("34");
            }
        }
    }

    @Test
    void abortsV33AtomicallyWhenNormalizedKeysCollideAcrossTablesAndPreflightDetectsIt() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV32 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("32"))
                    .load();
            assertThat(throughV32.migrate().migrationsExecuted).isEqualTo(32);

            final UUID tagId = UUID.randomUUID();
            final UUID otherTagId = UUID.randomUUID();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                execute(connection, """
                        INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility,
                                                       created_by, updated_by)
                        VALUES ('%s', 'sample_key', 'Sample key', 'Sample definition.', 'effect', 'public',
                                'test', 'test'),
                               ('%s', 'other-tag', 'Other tag', 'Other definition.', 'effect', 'public',
                                'test', 'test')
                        """.formatted(tagId, otherTagId));
                execute(connection, """
                        INSERT INTO canonical_card_tag_keys(alias_key, tag_id, key_type, created_by)
                        VALUES ('other-tag', '%s', 'primary', 'test'),
                               ('sample-key', '%s', 'alias', 'test')
                        """.formatted(otherTagId, otherTagId));

                assertThat(preflightRows(connection, "normalized_key", "sample_key"))
                        .anySatisfy(row -> {
                            assertThat(row.get("tag_key")).isEqualTo("sample_key");
                            assertThat(row.get("alias_key")).isEqualTo("sample-key");
                            assertThat(row.get("key_type")).isEqualTo("alias");
                        });
            }

            final Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThatThrownBy(latest::migrate)
                    .hasMessageContaining(
                            "V33 canonical card tag key collision across canonical_card_tags and canonical_card_tag_keys after hyphen normalization")
                    .hasMessageContaining("sample_key");

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(readString(connection,
                        "SELECT tag_key FROM canonical_card_tags WHERE id = '" + tagId + "'"))
                        .isEqualTo("sample_key");
                assertThat(readString(connection, """
                        SELECT alias_key FROM canonical_card_tag_keys
                        WHERE tag_id = '%s' AND key_type = 'alias'
                        """.formatted(otherTagId))).isEqualTo("sample-key");
                assertThat(readString(connection, """
                        SELECT version FROM flyway_schema_history
                        ORDER BY installed_rank DESC LIMIT 1
                        """)).isEqualTo("32");
            }
        }
    }

    @Test
    void preflightSqlReportsHealthySeedAfterV35() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            final Flyway flyway = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(flyway.migrate().migrationsExecuted).isEqualTo(35);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(preflightRows(connection, "conflict_type", null)).isEmpty();
                final List<Map<String, Object>> keyRows =
                        preflightRows(connection, "has_matching_primary_key", null);
                assertThat(keyRows).hasSize(15);
                assertThat(keyRows).allSatisfy(row -> {
                    assertThat(row.get("active_public")).isEqualTo(true);
                    assertThat(row.get("has_matching_primary_key")).isEqualTo(true);
                    assertThat(row.get("conflicting_key")).isEqualTo(false);
                    assertThat(row.get("alias_keys_on_tag")).isEqualTo(0L);
                });
            }
        }
    }

    @Test
    void abortsV35WhenExistingVocabularyConflicts() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV34 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("34"))
                    .load();
            assertThat(throughV34.migrate().migrationsExecuted).isEqualTo(34);

            insertCanonicalTagConflict(postgres, "draw_cards", "condition", null, null);
            insertCanonicalTagConflict(postgres, "mana_ramp", null, "Mana ramp edited", null);
            insertCanonicalTagConflict(postgres, "loot_cards", null, null, "Edited loot definition.");

            Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThatThrownBy(latest::migrate)
                    .hasMessageContaining("V35 canonical card tag conflict for existing key(s):")
                    .hasMessageContaining("draw_cards")
                    .hasMessageContaining("loot_cards")
                    .hasMessageContaining("mana_ramp");

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(countRows(connection, "canonical_card_tags")).isEqualTo(3);
                assertThat(countRows(connection, "canonical_card_tag_keys")).isZero();
                assertThat(readString(connection,
                        "SELECT family FROM canonical_card_tags WHERE tag_key = 'draw_cards'"))
                        .isEqualTo("condition");
                assertThat(readString(connection,
                        "SELECT label FROM canonical_card_tags WHERE tag_key = 'mana_ramp'"))
                        .isEqualTo("Mana ramp edited");
                assertThat(readString(connection,
                        "SELECT definition FROM canonical_card_tags WHERE tag_key = 'loot_cards'"))
                        .isEqualTo("Edited loot definition.");
            }
        }
    }

    private static void insertCanonicalTagConflict(PostgreSQLContainer<?> postgres, String key,
            String overrideFamily, String overrideLabel, String overrideDefinition) throws Exception {
        final CanonicalVocabularySeedFixture.Entry expected = seedEntry(key);
        final String family = overrideFamily != null ? overrideFamily : expected.family();
        final String label = overrideLabel != null ? overrideLabel : expected.label();
        final String definition = overrideDefinition != null ? overrideDefinition : expected.definition();
        try (Connection connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility,
                                                       status, merged_into_id, version, created_by, updated_by,
                                                       created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, 'public', 'active', NULL, 1, 'seed-test', 'seed-test',
                                now(), now())
                        """)) {
            statement.setObject(1, UUID.randomUUID());
            statement.setString(2, expected.key());
            statement.setString(3, label);
            statement.setString(4, definition);
            statement.setString(5, family);
            statement.executeUpdate();
        }
    }

    private static CanonicalVocabularySeedFixture.Entry seedEntry(String key) {
        return CanonicalVocabularySeedFixture.PLAYBOOK_VOCABULARY.stream()
                .filter(entry -> entry.key().equals(key))
                .findFirst()
                .orElseThrow();
    }

    private static void assertSeededCanonicalVocabulary(Connection connection) throws Exception {
        assertThat(countRows(connection, "canonical_card_tags")).isEqualTo(15);
        assertThat(readInt(connection, """
                SELECT count(*)::int FROM canonical_card_tags
                WHERE status = 'active' AND visibility = 'public' AND merged_into_id IS NULL AND version = 1
                """)).isEqualTo(15);
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT family, label, definition, status, visibility, merged_into_id, version
                FROM canonical_card_tags WHERE tag_key = ?
                """)) {
            for (final CanonicalVocabularySeedFixture.Entry entry
                    : CanonicalVocabularySeedFixture.PLAYBOOK_VOCABULARY) {
                statement.setString(1, entry.key());
                try (ResultSet resultSet = statement.executeQuery()) {
                    assertThat(resultSet.next()).as("seeded tag %s", entry.key()).isTrue();
                    assertThat(resultSet.getString("family")).as("%s family", entry.key()).isEqualTo(entry.family());
                    assertThat(resultSet.getString("label")).as("%s label", entry.key()).isEqualTo(entry.label());
                    assertThat(resultSet.getString("definition")).as("%s definition", entry.key())
                            .isEqualTo(entry.definition());
                    assertThat(resultSet.getString("status")).as("%s status", entry.key()).isEqualTo("active");
                    assertThat(resultSet.getString("visibility")).as("%s visibility", entry.key())
                            .isEqualTo("public");
                    assertThat(resultSet.getObject("merged_into_id")).isNull();
                    assertThat(resultSet.getInt("version")).isEqualTo(1);
                }
            }
        }
        assertThat(countRows(connection, "canonical_card_tag_keys")).isEqualTo(15);
        assertThat(countRows(connection, "canonical_card_tag_keys WHERE key_type = 'alias'")).isZero();
        assertThat(readInt(connection, """
                SELECT count(*)::int
                FROM canonical_card_tag_keys k
                JOIN canonical_card_tags t ON t.id = k.tag_id
                WHERE k.key_type = 'primary' AND k.alias_key = t.tag_key
                """)).isEqualTo(15);
        assertThat(countRows(connection, "canonical_card_tag_assignments")).isZero();
        assertThat(countRows(connection, "canonical_card_tag_proposals")).isZero();
        assertThat(countRows(connection, "tag_recommendations")).isZero();
        assertThat(countRows(connection, "tagging_vocabulary_snapshots")).isZero();
        assertThat(countRows(connection, "tagging_runs")).isZero();
        assertThat(countRows(connection, "tagging_vocabulary_gaps")).isZero();
    }

    private static void assertLargeSearchPlansUseTrigramIndexes(Connection connection, long userId, long formatId)
            throws Exception {
        execute(connection, """
                INSERT INTO cards (card_name, cmc, type_line, card_type, rarity, image_url, card_text)
                SELECT 'Benchmark card ' || n, 1, 'Sorcery', 'Sorcery', 'common', '',
                       repeat('ordinary card rules ', 8) ||
                           CASE WHEN n % 10000 = 0 THEN 'needle' ELSE 'common' END || n
                FROM generate_series(1, 100000) AS n
                """);
        execute(connection, """
                INSERT INTO decks (deck_name, format_id, user_id)
                SELECT 'Benchmark deck ' || n ||
                           CASE WHEN mod(n, 10000) = 0 THEN ' needle' ELSE '' END,
                       %d, %d
                FROM generate_series(1, 100000) AS n
                """.formatted(formatId, userId));
        execute(connection, "ANALYZE cards");
        execute(connection, "ANALYZE decks");

        assertThat(explain(connection,
                "SELECT id FROM cards WHERE lower(card_text) LIKE '%needle%' ESCAPE '\\'"))
                .contains("idx_cards_text_trgm");
        assertThat(explain(connection,
                "SELECT id FROM decks WHERE lower(deck_name) LIKE '%needle%' ESCAPE '\\'"))
                .contains("idx_decks_name_trgm");
    }

    private static String explain(Connection connection, String query) throws Exception {
        try (Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery("EXPLAIN (COSTS OFF) " + query)) {
            final StringBuilder plan = new StringBuilder();
            while (resultSet.next()) {
                plan.append(resultSet.getString(1)).append('\n');
            }
            return plan.toString();
        }
    }

    @Test
    void singleLabelMigrationPreservesEnglishLabelsForTagsAndProposals() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV27 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("27"))
                    .load();
            assertThat(throughV27.migrate().migrationsExecuted).isEqualTo(27);

            final UUID tagId = UUID.randomUUID();
            final UUID proposalId = UUID.randomUUID();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO canonical_card_tags(id, tag_key, label_es, label_en, definition, family,
                                                        visibility, created_by, updated_by)
                        VALUES (?, 'preserved-tag', 'Etiqueta anterior', 'English tag', 'Tag definition.',
                                'effect', 'public', 'test', 'test')
                        """)) {
                    statement.setObject(1, tagId);
                    statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement("""
                        INSERT INTO canonical_card_tag_proposals(id, proposed_key, label_es, label_en, definition,
                                                                 family, visibility, created_by)
                        VALUES (?, 'preserved-proposal', 'Propuesta anterior', 'English proposal',
                                'Proposal definition.', 'effect', 'public', 'test')
                        """)) {
                    statement.setObject(1, proposalId);
                    statement.executeUpdate();
                }
            }

            Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(8);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(readString(connection, "SELECT label FROM canonical_card_tags WHERE id = '" + tagId + "'"))
                        .isEqualTo("English tag");
                assertThat(readString(connection,
                        "SELECT label FROM canonical_card_tag_proposals WHERE id = '" + proposalId + "'"))
                        .isEqualTo("English proposal");
                assertThat(hasColumn(connection, "canonical_card_tags", "label_es")).isFalse();
                assertThat(hasColumn(connection, "canonical_card_tags", "label_en")).isFalse();
                assertThat(hasColumn(connection, "canonical_card_tag_proposals", "label_es")).isFalse();
                assertThat(hasColumn(connection, "canonical_card_tag_proposals", "label_en")).isFalse();
            }
        }
    }

    @Test
    void normalizesLegacyHyphenatedCardTagKeysAndRejectsHyphensAfterV33() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV32 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("32"))
                    .load();
            assertThat(throughV32.migrate().migrationsExecuted).isEqualTo(32);

            final UUID tagId = UUID.randomUUID();
            final UUID proposalId = UUID.randomUUID();
            final UUID runId = UUID.randomUUID();
            final UUID gapId = UUID.randomUUID();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                execute(connection, """
                        INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility,
                                                       created_by, updated_by)
                        VALUES ('%s', 'legacy-draw-cards', 'Legacy draw', 'Legacy draw definition.', 'effect',
                                'public', 'test', 'test')
                        """.formatted(tagId));
                execute(connection, """
                        INSERT INTO canonical_card_tag_keys(alias_key, tag_id, key_type, created_by)
                        VALUES ('legacy-draw-cards', '%s', 'primary', 'test')
                        """.formatted(tagId));
                execute(connection, """
                        INSERT INTO canonical_card_tag_proposals(id, proposed_key, label, definition, family,
                                                                 visibility, created_by)
                        VALUES ('%s', 'extra-turns', 'Extra turns', 'Takes extra turns.', 'effect', 'public',
                                'test')
                        """.formatted(proposalId));
                execute(connection, """
                        INSERT INTO tagging_vocabulary_snapshots(version, fingerprint, snapshot)
                        VALUES (1, '%s', '[]'::jsonb)
                        """.formatted("c".repeat(64)));
                execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, playbook_version, vocabulary_version,
                                                 vocabulary_fingerprint, started_at, completed_at)
                        VALUES ('%s', 'full', 'completed', '0.2', 1, '%s', now(), now())
                        """.formatted(runId, "d".repeat(64)));
                execute(connection, """
                        INSERT INTO tagging_vocabulary_gaps(id, run_id, oracle_id, suggested_key, explanation)
                        VALUES ('%s', '%s', '%s', 'draw-extra', 'Missing concept.')
                        """.formatted(gapId, runId, UUID.randomUUID()));
            }

            Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(3);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(readString(connection,
                        "SELECT tag_key FROM canonical_card_tags WHERE id = '" + tagId + "'"))
                        .isEqualTo("legacy_draw_cards");
                assertThat(readString(connection,
                        "SELECT alias_key FROM canonical_card_tag_keys WHERE tag_id = '" + tagId + "'"))
                        .isEqualTo("legacy_draw_cards");
                assertThat(readString(connection,
                        "SELECT proposed_key FROM canonical_card_tag_proposals WHERE id = '" + proposalId + "'"))
                        .isEqualTo("extra_turns");
                assertThat(readString(connection,
                        "SELECT suggested_key FROM tagging_vocabulary_gaps WHERE id = '" + gapId + "'"))
                        .isEqualTo("draw_extra");

                assertThatThrownBy(() -> execute(connection,
                        "UPDATE canonical_card_tags SET tag_key = 'draw-cards' WHERE id = '" + tagId + "'"))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> execute(connection,
                        "UPDATE canonical_card_tag_keys SET alias_key = 'draw-cards' WHERE tag_id = '"
                                + tagId + "'"))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> execute(connection,
                        "UPDATE canonical_card_tag_proposals SET proposed_key = 'extra-turns' WHERE id = '"
                                + proposalId + "'"))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> execute(connection,
                        "UPDATE tagging_vocabulary_gaps SET suggested_key = 'draw-extra' WHERE id = '"
                                + gapId + "'"))
                        .isInstanceOf(SQLException.class);
            }
        }
    }

    @Test
    void abortsV33WhenNormalizedTagKeysCollide() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV32 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("32"))
                    .load();
            assertThat(throughV32.migrate().migrationsExecuted).isEqualTo(32);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                execute(connection, """
                        INSERT INTO canonical_card_tags(id, tag_key, label, definition, family, visibility,
                                                       created_by, updated_by)
                        VALUES ('%s', 'draw-cards', 'Card draw', 'Draws cards.', 'effect', 'public',
                                'test', 'test'),
                               ('%s', 'draw_cards', 'Card draw', 'Draws cards.', 'effect', 'public',
                                'test', 'test')
                        """.formatted(UUID.randomUUID(), UUID.randomUUID()));
            }

            Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThatThrownBy(latest::migrate)
                    .hasMessageContaining("V33 canonical card tag key collision after hyphen normalization")
                    .hasMessageContaining("draw_cards");
        }
    }

    @Test
    void tagsLegacyFailedRunsAndEnforcesTaggingRunErrorAndCheckpointChecks() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV33 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("33"))
                    .load();
            assertThat(throughV33.migrate().migrationsExecuted).isEqualTo(33);

            final UUID failedRunId = UUID.randomUUID();
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                execute(connection, """
                        INSERT INTO tagging_vocabulary_snapshots(version, fingerprint, snapshot)
                        VALUES (1, '%s', '[]'::jsonb)
                        """.formatted("a".repeat(64)));
                execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, playbook_version, vocabulary_version,
                                                 vocabulary_fingerprint, started_at, completed_at)
                        VALUES ('%s', 'full', 'failed', '0.2', 1, '%s', now(), now())
                        """.formatted(failedRunId, "b".repeat(64)));
            }

            Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(2);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(readString(connection,
                        "SELECT error_code FROM tagging_runs WHERE id = '" + failedRunId + "'"))
                        .isEqualTo("LEGACY_FAILURE");
                assertThatThrownBy(() -> execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, playbook_version, vocabulary_version,
                                                 vocabulary_fingerprint, started_at, completed_at)
                        VALUES ('%s', 'full', 'failed', '0.2', 1, '%s', now(), now())
                        """.formatted(UUID.randomUUID(), "c".repeat(64))))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, error_code, playbook_version,
                                                 vocabulary_version, vocabulary_fingerprint, started_at,
                                                 completed_at)
                        VALUES ('%s', 'full', 'completed', 'INTERNAL_ERROR', '0.2', 1, '%s', now(), now())
                        """.formatted(UUID.randomUUID(), "d".repeat(64))))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, error_code, playbook_version,
                                                 vocabulary_version, vocabulary_fingerprint,
                                                 checkpoint_oracle_id, started_at, completed_at)
                        VALUES ('%s', 'full', 'failed', 'INTERNAL_ERROR', '0.2', 1, '%s', '%s', now(), now())
                        """.formatted(UUID.randomUUID(), "e".repeat(64), UUID.randomUUID())))
                        .isInstanceOf(SQLException.class);
                assertThatThrownBy(() -> execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, playbook_version, vocabulary_version,
                                                 vocabulary_fingerprint, checkpoint_card_id, started_at,
                                                 completed_at)
                        VALUES ('%s', 'full', 'completed', '0.2', 1, '%s', 0, now(), now())
                        """.formatted(UUID.randomUUID(), "f".repeat(64))))
                        .isInstanceOf(SQLException.class);
                execute(connection, """
                        INSERT INTO tagging_runs(id, mode, status, playbook_version, vocabulary_version,
                                                 vocabulary_fingerprint, checkpoint_card_id, started_at,
                                                 completed_at)
                        VALUES ('%s', 'full', 'completed', '0.2', 1, '%s', 42, now(), now())
                        """.formatted(UUID.randomUUID(), "1".repeat(64)));
            }
        }
    }

    @Test
    void upgradesExistingCardDeckRowsToNonfoil() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            Flyway throughV17 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("17"))
                    .load();
            assertThat(throughV17.migrate().migrationsExecuted).isEqualTo(17);

            final long userId;
            final long formatId;
            final long deckId;
            final long cardId;
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                userId = insertUser(connection);
                execute(connection, "UPDATE users SET pending_email = ' Legacy@Example.COM ' WHERE id = " + userId);
                execute(connection, """
                        INSERT INTO account_action_tokens(user_id, purpose, token_hash, created_at, expires_at, context)
                        VALUES (%d, 'EMAIL_CHANGE', 'v23-legacy-token-hash', now(), now() + interval '1 day',
                                ' Legacy@Example.COM ')
                        """.formatted(userId));
                formatId = formatId(connection, "Standard");
                deckId = insertDeck(connection, "V17 Deck", formatId, userId);
                cardId = insertCard(connection, "V17 Card", false, null);
                insertDeckCard(connection, deckId, cardId, 2, "main");
            }

            final Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(18);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(readString(connection,
                        "SELECT pending_email FROM users WHERE id = " + userId))
                        .isEqualTo("legacy@example.com");
                assertThat(readString(connection,
                        "SELECT context FROM account_action_tokens WHERE token_hash = 'v23-legacy-token-hash'"))
                        .isEqualTo("legacy@example.com");
                assertThat(readString(connection,
                        "SELECT finish FROM card_deck WHERE deck_id = " + deckId + " AND card_id = " + cardId))
                        .isEqualTo("nonfoil");
                assertThat(readInt(connection, "SELECT version::int FROM decks WHERE id = " + deckId)).isEqualTo(1);
                assertThatThrownBy(() -> insertDeckCardWithFinish(connection, deckId, cardId, 1, "main", "nonfoil"))
                        .isInstanceOf(SQLException.class);
                insertDeckCardWithFinish(connection, deckId, cardId, 1, "main", "foil");
                assertThat(countRows(connection, "card_deck WHERE deck_id = " + deckId)).isEqualTo(2);
            }
        }
    }

    @Test
    void compactsExistingCardColorIdentityFromNormalizedRows() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
                .withDatabaseName("mtg_test")
                .withUsername("test")
                .withPassword("test")) {
            postgres.start();

            final Flyway throughV29 = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .target(MigrationVersion.fromVersion("29"))
                    .load();
            assertThat(throughV29.migrate().migrationsExecuted).isEqualTo(29);

            final long fromChildren;
            final long csvFallback;
            final long colorless;
            final long emptyColorless;
            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                fromChildren = insertColorIdentityCard(connection, "Identity from children", "B,R");
                insertColorIdentity(connection, fromChildren, "B");
                insertColorIdentity(connection, fromChildren, "R");
                csvFallback = insertColorIdentityCard(connection, "CSV fallback", "G,W");
                colorless = insertColorIdentityCard(connection, "Colorless", null);
                emptyColorless = insertColorIdentityCard(connection, "Legacy empty colorless", "");
            }

            final Flyway latest = Flyway.configure()
                    .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration")
                    .load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(6);

            try (Connection connection = DriverManager.getConnection(
                    postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
                assertThat(readString(connection, "SELECT color_identity FROM cards WHERE id = " + fromChildren))
                        .isEqualTo("BR");
                assertThat(readString(connection, "SELECT color_identity FROM cards WHERE id = " + csvFallback))
                        .isEqualTo("GW");
                assertThat(readString(connection, "SELECT color_identity FROM cards WHERE id = " + colorless))
                        .isNull();
                assertThat(readString(connection, "SELECT color_identity FROM cards WHERE id = " + emptyColorless))
                        .isNull();
                assertThatThrownBy(() -> insertColorIdentityCard(connection, "Invalid CSV after migration", "B,R"))
                        .isInstanceOf(SQLException.class);
            }
        }
    }

    private static List<Map<String, Object>> preflightRows(Connection connection, String requiredColumn,
            String expectedValue) throws Exception {
        final String script = Files.readString(Path.of("docs/migration-preflight.sql"))
                .replaceAll("(?m)^\\s*--.*$", "");
        final List<Map<String, Object>> matches = new ArrayList<>();
        for (final String rawStatement : script.split(";")) {
            final String statementText = rawStatement.trim();
            if (statementText.isEmpty()) {
                continue;
            }
            try (Statement statement = connection.createStatement();
                    ResultSet resultSet = statement.executeQuery(statementText)) {
                final ResultSetMetaData metaData = resultSet.getMetaData();
                boolean hasColumn = false;
                for (int column = 1; column <= metaData.getColumnCount(); column++) {
                    if (metaData.getColumnLabel(column).equalsIgnoreCase(requiredColumn)) {
                        hasColumn = true;
                    }
                }
                if (!hasColumn) {
                    continue;
                }
                while (resultSet.next()) {
                    final Map<String, Object> row = new LinkedHashMap<>();
                    for (int column = 1; column <= metaData.getColumnCount(); column++) {
                        row.put(metaData.getColumnLabel(column), resultSet.getObject(column));
                    }
                    final Object value = row.get(requiredColumn);
                    if (expectedValue == null
                            || (value != null && value.toString().equals(expectedValue))) {
                        matches.add(row);
                    }
                }
            }
        }
        return matches;
    }

    private static void assertCoreTablesExist(Connection connection) throws Exception {
        for (String table : new String[]{
                "users", "sets", "cards", "card_colors", "card_color_identity",
                "card_types", "card_supertypes", "card_subtypes", "card_keywords",
                "card_faces", "card_rulings", "formats", "card_legality", "decks",
                "card_deck", "deck_commander", "tags", "card_tag", "card_relationships",
                "import_seen", "import_ruling", "refresh_tokens", "auth_rate_limit_buckets",
                "account_action_tokens", "collection_entries", "deck_folders", "deck_notifications",
                "deck_share_links", "canonical_card_tags", "canonical_card_tag_keys",
                "canonical_card_tag_assignments", "canonical_card_tag_proposals", "canonical_card_tag_audit",
                "tagging_vocabulary_snapshots", "tagging_runs", "tagging_run_items",
                "tag_recommendations", "tagging_vocabulary_gaps", "auth_email_outbox"}) {
            assertThat(hasTable(connection, table)).as("table %s", table).isTrue();
        }
    }

    private static void assertCanonicalColumns(Connection connection) throws Exception {
        assertThat(hasColumn(connection, "cards", "set_id")).isTrue();
        assertThat(hasColumn(connection, "cards", "related_card_id")).isTrue();
        assertThat(hasColumn(connection, "cards", "is_basic_land")).isTrue();
        assertThat(hasColumn(connection, "cards", "scryfall_id")).isTrue();
        assertThat(hasColumn(connection, "cards", "oracle_id")).isTrue();
        assertThat(hasColumn(connection, "cards", "copies_limit")).isTrue();
        assertThat(hasColumn(connection, "cards", "loyalty")).isTrue();
        assertThat(hasColumn(connection, "cards", "layout")).isTrue();
        assertThat(hasColumn(connection, "cards", "is_obsolete")).isTrue();
        assertThat(hasColumn(connection, "cards", "art_crop_url")).isTrue();

        assertThat(hasColumn(connection, "decks", "format_id")).isTrue();
        assertThat(hasColumn(connection, "decks", "is_private")).isTrue();
        assertThat(hasColumn(connection, "decks", "created_at")).isTrue();
        assertThat(hasColumn(connection, "decks", "updated_at")).isTrue();
        assertThat(hasColumn(connection, "decks", "status")).isTrue();
        assertThat(hasColumn(connection, "decks", "version")).isTrue();
        assertThat(hasColumn(connection, "decks", "published_at")).isTrue();
        assertThat(hasColumn(connection, "decks", "folder_id")).isTrue();
        assertThat(hasColumn(connection, "decks", "cover_card_id")).isTrue();
        assertThat(hasColumn(connection, "decks", "cover_manual")).isTrue();
        assertThat(hasColumn(connection, "decks", "submitted_at")).isTrue();
        assertThat(hasColumn(connection, "decks", "reviewed_at")).isTrue();
        assertThat(hasColumn(connection, "decks", "reviewed_by")).isTrue();
        assertThat(hasColumn(connection, "decks", "review_note")).isTrue();
        assertThat(hasColumn(connection, "card_deck", "added_at")).isTrue();
        assertThat(hasColumn(connection, "card_deck", "finish")).isTrue();
        assertThat(hasIndex(connection, "idx_decks_cover")).isTrue();
        assertThat(hasIndex(connection, "idx_card_deck_deck_added")).isTrue();

        assertThat(hasColumn(connection, "deck_share_links", "deck_id")).isTrue();
        assertThat(hasColumn(connection, "deck_share_links", "token_hash")).isTrue();
        assertThat(hasColumn(connection, "deck_share_links", "created_by")).isTrue();
        assertThat(hasColumn(connection, "deck_share_links", "created_at")).isTrue();
        assertThat(hasColumn(connection, "deck_share_links", "expires_at")).isTrue();
        assertThat(hasColumn(connection, "deck_share_links", "revoked_at")).isTrue();
        assertThat(hasColumn(connection, "deck_share_links", "revoked_by")).isTrue();
        assertThat(hasIndex(connection, "idx_deck_share_links_deck")).isTrue();
        assertThat(hasIndex(connection, "idx_deck_share_links_expires")).isTrue();

        assertThat(hasColumn(connection, "canonical_card_tags", "id")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tags", "tag_key")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tags", "label")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tags", "label_es")).isFalse();
        assertThat(hasColumn(connection, "canonical_card_tags", "label_en")).isFalse();
        assertThat(hasColumn(connection, "canonical_card_tags", "family")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tags", "visibility")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tags", "status")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tags", "merged_into_id")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_keys", "alias_key")).isTrue();
        assertThat(hasIndex(connection, "uq_canonical_card_tag_keys_alias_key")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_assignments", "oracle_id")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_assignments", "fallback_card_id")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_assignments", "intensity")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_assignments", "confidence")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_assignments", "is_locked")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_assignments", "evidence")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_proposals", "status")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_proposals", "label")).isTrue();
        assertThat(hasColumn(connection, "canonical_card_tag_proposals", "label_es")).isFalse();
        assertThat(hasColumn(connection, "canonical_card_tag_proposals", "label_en")).isFalse();
        assertThat(hasColumn(connection, "canonical_card_tag_audit", "actor")).isTrue();

        assertThat(hasColumn(connection, "deck_folders", "user_id")).isTrue();
        assertThat(hasColumn(connection, "deck_folders", "parent_id")).isTrue();
        assertThat(hasColumn(connection, "deck_folders", "name")).isTrue();
        assertThat(hasIndex(connection, "idx_deck_folders_user_parent")).isTrue();
        assertThat(hasIndex(connection, "idx_decks_folder")).isTrue();

        assertThat(hasColumn(connection, "formats", "max_copies")).isTrue();
        assertThat(hasColumn(connection, "formats", "singleton")).isTrue();
        assertThat(hasColumn(connection, "formats", "requires_commander")).isTrue();
        assertThat(hasColumn(connection, "formats", "max_sideboard_size")).isTrue();
        assertThat(hasColumn(connection, "formats", "tracks_legality")).isTrue();

        assertThat(hasColumn(connection, "card_legality", "format_id")).isTrue();
        assertThat(hasColumn(connection, "deck_commander", "deck_id")).isTrue();
        assertThat(hasColumn(connection, "deck_commander", "card_id")).isTrue();
        assertThat(hasColumn(connection, "users", "role")).isTrue();
        assertThat(hasColumn(connection, "users", "is_active")).isTrue();

        assertThat(hasColumn(connection, "refresh_tokens", "user_id")).isTrue();
        assertThat(hasColumn(connection, "refresh_tokens", "token_hash")).isTrue();
        assertThat(hasColumn(connection, "refresh_tokens", "expires_at")).isTrue();
        assertThat(hasColumn(connection, "refresh_tokens", "revoked_at")).isTrue();
        assertThat(hasColumn(connection, "auth_rate_limit_buckets", "bucket_key")).isTrue();
        assertThat(hasColumn(connection, "auth_rate_limit_buckets", "window_start_epoch")).isTrue();
        assertThat(hasColumn(connection, "auth_rate_limit_buckets", "request_count")).isTrue();
        assertThat(hasColumn(connection, "auth_rate_limit_buckets", "updated_at")).isTrue();
        assertThat(hasColumn(connection, "users", "email_verified_at")).isTrue();
        assertThat(hasColumn(connection, "users", "pending_email")).isTrue();
        assertThat(hasColumn(connection, "account_action_tokens", "user_id")).isTrue();
        assertThat(hasColumn(connection, "account_action_tokens", "purpose")).isTrue();
        assertThat(hasColumn(connection, "account_action_tokens", "context")).isTrue();
        assertThat(hasColumn(connection, "account_action_tokens", "token_hash")).isTrue();
        assertThat(hasColumn(connection, "account_action_tokens", "expires_at")).isTrue();
        assertThat(hasColumn(connection, "account_action_tokens", "consumed_at")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "message_type")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "purpose")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "recipient")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "encrypted_token")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "token_expires_at")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "attempt_count")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "next_attempt_at")).isTrue();
        assertThat(hasColumn(connection, "auth_email_outbox", "locked_until")).isTrue();
        assertThat(hasIndex(connection, "idx_auth_email_outbox_due")).isTrue();
        assertThat(hasIndex(connection, "idx_auth_email_outbox_expiry")).isTrue();

        assertThat(hasColumn(connection, "collection_entries", "user_id")).isTrue();
        assertThat(hasColumn(connection, "collection_entries", "card_id")).isTrue();
        assertThat(hasColumn(connection, "collection_entries", "finish")).isTrue();
        assertThat(hasColumn(connection, "collection_entries", "condition")).isTrue();
        assertThat(hasColumn(connection, "collection_entries", "language")).isTrue();
        assertThat(hasColumn(connection, "collection_entries", "quantity")).isTrue();
        assertThat(hasColumn(connection, "collection_entries", "updated_at")).isTrue();
    }

    private static void assertLegacyColumnsAreGone(Connection connection) throws Exception {
        assertThat(hasColumn(connection, "decks", "deck_type")).isFalse();
        assertThat(hasColumn(connection, "decks", "private")).isFalse();
        assertThat(hasColumn(connection, "cards", "card_set")).isFalse();
        assertThat(hasColumn(connection, "cards", "embedding")).isFalse();
        assertThat(hasColumn(connection, "cards", "unlimited_copies")).isFalse();
    }

    private static void assertSeedFormats(Connection connection) throws Exception {
        assertThat(countFormats(connection)).isEqualTo(7);

        FormatRules standard = readFormat(connection, "Standard");
        assertThat(standard.minDeckSize()).isEqualTo(60);
        assertThat(standard.maxDeckSize()).isNull();
        assertThat(standard.maxSideboardSize()).isEqualTo(15);
        assertThat(standard.maxCopies()).isEqualTo(4);
        assertThat(standard.singleton()).isFalse();
        assertThat(standard.requiresCommander()).isFalse();
        assertThat(standard.tracksLegality()).isTrue();

        FormatRules commander = readFormat(connection, "Commander");
        assertThat(commander.minDeckSize()).isEqualTo(100);
        assertThat(commander.maxDeckSize()).isEqualTo(100);
        assertThat(commander.maxCopies()).isEqualTo(1);
        assertThat(commander.singleton()).isTrue();
        assertThat(commander.requiresCommander()).isTrue();
        assertThat(commander.tracksLegality()).isTrue();

        FormatRules casual = readFormat(connection, "Casual");
        assertThat(casual.minDeckSize()).isZero();
        assertThat(casual.maxDeckSize()).isNull();
        assertThat(casual.maxSideboardSize()).isNull();
        assertThat(casual.maxCopies()).isEqualTo(4);
        assertThat(casual.singleton()).isFalse();
        assertThat(casual.requiresCommander()).isFalse();
        assertThat(casual.tracksLegality()).isFalse();

        for (String name : new String[]{"Modern", "Legacy", "Vintage", "Pauper"}) {
            FormatRules rules = readFormat(connection, name);
            assertThat(rules.minDeckSize()).as(name).isEqualTo(60);
            assertThat(rules.maxCopies()).as(name).isEqualTo(4);
            assertThat(rules.tracksLegality()).as(name).isTrue();
        }
    }

    private static void assertImportSupport(Connection connection) throws Exception {
        // Existing rows are not obsolete by default; only the importer sets the mark.
        long cardId = insertCard(connection, "Obsolete Candidate", false, null);
        assertThat(readBoolean(connection, "SELECT is_obsolete FROM cards WHERE id = " + cardId)).isFalse();

        execute(connection, "UPDATE cards SET is_obsolete = TRUE WHERE id = " + cardId);
        assertThat(readBoolean(connection, "SELECT is_obsolete FROM cards WHERE id = " + cardId)).isTrue();

        assertThat(hasIndex(connection, "idx_cards_obsolete")).isTrue();
        assertThat(hasIndex(connection, "idx_cards_name_trgm")).isTrue();

        // import_seen is UNLOGGED and keyed by run plus printing.
        assertThat(tablePersistence(connection, "import_seen")).isEqualTo("u");
        UUID runId = UUID.randomUUID();
        UUID scryfallId = UUID.randomUUID();
        insertImportSeen(connection, runId, scryfallId);
        assertThatThrownBy(() -> insertImportSeen(connection, runId, scryfallId))
                .isInstanceOf(SQLException.class);

        // import_ruling mirrors the same staging pattern for rulings.
        assertThat(tablePersistence(connection, "import_ruling")).isEqualTo("u");
        assertThat(hasColumn(connection, "import_ruling", "oracle_id")).isTrue();
        assertThat(hasColumn(connection, "import_ruling", "published_at")).isTrue();
        assertThat(hasColumn(connection, "import_ruling", "comment")).isTrue();
        assertThat(hasColumn(connection, "import_ruling", "source")).isTrue();
    }

    private static void assertDeckStateConstraints(Connection connection, long formatId, long userId)
            throws Exception {
        long deckId = insertDeck(connection, "Draft Deck", formatId, userId);

        // New decks are drafts, version 1 and have no publication timestamp.
        assertThat(readString(connection, "SELECT status FROM decks WHERE id = " + deckId)).isEqualTo("draft");
        assertThat(readString(connection, "SELECT published_at::text FROM decks WHERE id = " + deckId)).isNull();
        assertThat(readInt(connection, "SELECT version::int FROM decks WHERE id = " + deckId)).isEqualTo(1);
        assertThatThrownBy(() -> execute(connection,
                "UPDATE decks SET version = 0 WHERE id = " + deckId))
                .isInstanceOf(SQLException.class);

        // Only the two known states are accepted.
        assertThatThrownBy(() -> execute(connection,
                "UPDATE decks SET status = 'archived' WHERE id = " + deckId))
                .isInstanceOf(SQLException.class);

        // Published requires a timestamp, and the timestamp requires published.
        assertThatThrownBy(() -> execute(connection,
                "UPDATE decks SET status = 'published' WHERE id = " + deckId))
                .isInstanceOf(SQLException.class);

        // Published decks cannot stay private.
        assertThatThrownBy(() -> execute(connection,
                "UPDATE decks SET status = 'published', published_at = now() WHERE id = " + deckId))
                .isInstanceOf(SQLException.class);

        execute(connection, "UPDATE decks SET status = 'published', published_at = now(), is_private = FALSE "
                + "WHERE id = " + deckId);
        assertThat(readString(connection, "SELECT status FROM decks WHERE id = " + deckId)).isEqualTo("published");

        assertThatThrownBy(() -> execute(connection,
                "UPDATE decks SET published_at = NULL WHERE id = " + deckId))
                .isInstanceOf(SQLException.class);
    }

    private static void assertCardDeckIntegrity(Connection connection, long formatId, long userId)
            throws Exception {
        // Format policy no longer lives in the database.
        assertThat(hasTrigger(connection, "card_deck", "enforce_card_quantity_limit")).isFalse();
        assertThat(hasFunction(connection, "check_card_quantity")).isFalse();

        long deckId = insertDeck(connection, "Draft Deck", formatId, userId);
        long legalCard = insertCard(connection, "Legal Card", false, null);
        long bannedCard = insertCard(connection, "Banned Card", false, null);
        long basicLand = insertCard(connection, "Plains", true, null);

        insertLegality(connection, legalCard, formatId, "legal");
        insertLegality(connection, bannedCard, formatId, "banned");

        // Shape is still enforced: quantity and section.
        assertThatThrownBy(() -> insertDeckCard(connection, deckId, legalCard, 0, "main"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> insertDeckCard(connection, deckId, legalCard, 10_000, "sideboard"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> insertDeckCard(connection, deckId, legalCard, 1, "banana"))
                .isInstanceOf(SQLException.class);

        // A draft may be illegal and incomplete: the database accepts it.
        insertDeckCard(connection, deckId, legalCard, 5, "main");
        insertDeckCard(connection, deckId, bannedCard, 3, "main");
        insertDeckCard(connection, deckId, basicLand, 40, "main");

        // One row per (deck, card, section, finish) is still guaranteed.
        assertThatThrownBy(() -> insertDeckCard(connection, deckId, legalCard, 1, "main"))
                .isInstanceOf(SQLException.class);

        // Two finishes of the same card and section are allowed; a duplicate
        // finish and an unknown finish are rejected.
        long finishCard = insertCard(connection, "Finish Card", false, null);
        insertDeckCardWithFinish(connection, deckId, finishCard, 2, "sideboard", "foil");
        insertDeckCardWithFinish(connection, deckId, finishCard, 1, "sideboard", "etched");
        assertThatThrownBy(() -> insertDeckCardWithFinish(connection, deckId, finishCard, 1, "sideboard", "foil"))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> insertDeckCardWithFinish(connection, deckId, finishCard, 1, "sideboard", "shiny"))
                .isInstanceOf(SQLException.class);
        assertThat(readString(connection,
                "SELECT finish FROM card_deck WHERE deck_id = " + deckId + " AND card_id = " + legalCard
                        + " AND section = 'main' ORDER BY id LIMIT 1")).isEqualTo("nonfoil");

        // copies_limit expresses NULL (defer), 0 (no limit) and N (exact cap).
        long unlimitedCard = insertCard(connection, "Persistent Petitioners", false, 0);
        long cappedCard = insertCard(connection, "Seven Dwarves", false, 7);
        assertThat(readInt(connection, "SELECT copies_limit FROM cards WHERE id = " + unlimitedCard)).isZero();
        assertThat(readInt(connection, "SELECT copies_limit FROM cards WHERE id = " + cappedCard)).isEqualTo(7);
        assertThat(readString(connection, "SELECT copies_limit::text FROM cards WHERE id = " + legalCard)).isNull();

        assertThatThrownBy(() -> execute(connection,
                "UPDATE cards SET copies_limit = -1 WHERE id = " + cappedCard))
                .isInstanceOf(SQLException.class);
    }

    private static void assertDeckCommanderIntegrity(Connection connection, long formatId, long userId)
            throws Exception {
        long deckId = insertDeck(connection, "Commander Deck", formatId, userId);
        long commander = insertCard(connection, "Commander", false, null);
        long secondCard = insertCard(connection, "Second Commander", false, null);

        // The database stores the role only: it does not require a main-deck row
        // (that is Java policy) and it allows the pair mechanics it cannot know.
        insertDeckCommander(connection, deckId, commander);
        insertDeckCommander(connection, deckId, secondCard);

        // One row per (deck, card).
        assertThatThrownBy(() -> insertDeckCommander(connection, deckId, commander))
                .isInstanceOf(SQLException.class);

        // Deleting the deck cascades to its commanders.
        long transientDeck = insertDeck(connection, "Transient Commander Deck", formatId, userId);
        insertDeckCommander(connection, transientDeck, commander);
        execute(connection, "DELETE FROM decks WHERE id = " + transientDeck);
        assertThat(countRows(connection, "deck_commander WHERE deck_id = " + transientDeck)).isZero();

        // Deleting the card cascades too, without touching the deck.
        execute(connection, "DELETE FROM cards WHERE id = " + secondCard);
        assertThat(countRows(connection, "deck_commander WHERE card_id = " + secondCard)).isZero();
        assertThat(countRows(connection, "decks WHERE id = " + deckId)).isEqualTo(1);
    }

    private static void assertShareLinkIntegrity(Connection connection, long formatId, long userId)
            throws Exception {
        final long deckId = insertDeck(connection, "Share Link Smoke Deck", formatId, userId);
        execute(connection, """
                INSERT INTO deck_share_links(deck_id, token_hash, created_by, expires_at)
                VALUES (%d, '%s', %d, now() + interval '1 day')
                """.formatted(deckId, "a".repeat(64), userId));
        assertThat(countRows(connection, "deck_share_links WHERE deck_id = " + deckId)).isEqualTo(1);

        // Token hashes are unique.
        assertThatThrownBy(() -> execute(connection, """
                INSERT INTO deck_share_links(deck_id, token_hash, created_by, expires_at)
                VALUES (%d, '%s', %d, now() + interval '1 day')
                """.formatted(deckId, "a".repeat(64), userId))).isInstanceOf(SQLException.class);

        // Expiry must be after creation and revocation cannot predate creation.
        assertThatThrownBy(() -> execute(connection, """
                INSERT INTO deck_share_links(deck_id, token_hash, created_by, created_at, expires_at)
                VALUES (%d, '%s', %d, now(), now() - interval '1 hour')
                """.formatted(deckId, "b".repeat(64), userId))).isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection, """
                INSERT INTO deck_share_links(deck_id, token_hash, created_by, created_at, expires_at, revoked_at)
                VALUES (%d, '%s', %d, now(), now() + interval '1 day', now() - interval '1 hour')
                """.formatted(deckId, "c".repeat(64), userId))).isInstanceOf(SQLException.class);

        // Deleting the deck cascades to its links.
        execute(connection, "DELETE FROM decks WHERE id = " + deckId);
        assertThat(countRows(connection, "deck_share_links WHERE deck_id = " + deckId)).isZero();
    }

    private static void assertCanonicalCardTagSchema(Connection connection) throws Exception {
        assertThat(hasIndex(connection, "uq_canonical_card_tag_keys_alias_key")).isTrue();
        assertThat(hasIndex(connection, "uq_canonical_card_tag_assignments_oracle")).isTrue();
        assertThat(hasIndex(connection, "uq_canonical_card_tag_assignments_fallback")).isTrue();
        assertThat(hasConstraint(connection, "ck_canonical_card_tags_tag_key_normalized")).isTrue();
        assertThat(hasConstraint(connection, "ck_canonical_card_tag_keys_normalized")).isTrue();
        assertThat(hasConstraint(connection, "ck_canonical_card_tag_proposals_key")).isTrue();
    }

    private static void assertTaggerEvidenceSchema(Connection connection) throws Exception {
        for (String table : new String[]{
                "tagger_import_runs", "tagger_import_tags", "tagger_import_evidence",
                "tagger_canonical_tag_mappings"}) {
            assertThat(hasTable(connection, table)).as("table %s", table).isTrue();
        }
        for (String column : new String[]{
                "id", "version", "sha256", "status", "tags_count", "evidence_count",
                "unknown_oracle_count", "error_count", "completed_at"}) {
            assertThat(hasColumn(connection, "tagger_import_runs", column))
                    .as("tagger_import_runs.%s", column).isTrue();
        }
        for (String column : new String[]{
                "tagger_tag_id", "slug", "label", "uri", "tag_type", "parent_ids", "child_ids", "aliases"}) {
            assertThat(hasColumn(connection, "tagger_import_tags", column))
                    .as("tagger_import_tags.%s", column).isTrue();
        }
        for (String column : new String[]{"oracle_id", "weight", "annotation"}) {
            assertThat(hasColumn(connection, "tagger_import_evidence", column))
                    .as("tagger_import_evidence.%s", column).isTrue();
        }
        assertThat(columnType(connection, "tagger_import_tags", "parent_ids")).isEqualTo("jsonb");
        assertThat(columnType(connection, "tagger_import_tags", "child_ids")).isEqualTo("jsonb");
        assertThat(columnType(connection, "tagger_import_tags", "aliases")).isEqualTo("jsonb");
        assertThat(hasColumn(connection, "tagger_canonical_tag_mappings", "revoked_by")).isTrue();
        assertThat(hasColumn(connection, "tagger_canonical_tag_mappings", "revoked_at")).isTrue();

        for (String index : new String[]{
                "uq_tagger_import_runs_completed_sha256", "idx_tagger_import_runs_latest",
                "idx_tagger_import_tags_tag_id", "idx_tagger_import_evidence_oracle",
                "idx_tagger_import_evidence_tag", "uq_tagger_canonical_tag_mappings_active",
                "idx_tagger_canonical_tag_mappings_canonical"}) {
            assertThat(hasIndex(connection, index)).as("index %s", index).isTrue();
        }
        for (String constraint : new String[]{
                "ck_tagger_import_runs_completion", "uq_tagger_import_tags_version_id",
                "fk_tagger_import_evidence_tag", "uq_tagger_import_evidence_identity",
                "ck_tagger_canonical_tag_mappings_revocation"}) {
            assertThat(hasConstraint(connection, constraint)).as("constraint %s", constraint).isTrue();
        }
    }

    private static void assertTaggingPipelineSchema(Connection connection) throws Exception {
        for (String column : new String[]{"version", "fingerprint", "snapshot", "created_at"}) {
            assertThat(hasColumn(connection, "tagging_vocabulary_snapshots", column)).isTrue();
        }
        for (String column : new String[]{"mode", "status", "error_code", "checkpoint_oracle_id",
                "checkpoint_card_id", "provider", "model", "playbook_version",
                "vocabulary_version", "vocabulary_fingerprint", "processed_count", "skipped_count",
                "proposed_count", "abstained_count", "failed_count", "input_tokens", "output_tokens",
                "estimated_cost", "duration_millis", "started_at", "completed_at"}) {
            assertThat(hasColumn(connection, "tagging_runs", column)).as("tagging_runs.%s", column).isTrue();
        }
        for (String column : new String[]{"run_id", "oracle_id", "fallback_card_id", "content_fingerprint",
                "outcome", "error_code", "created_at"}) {
            assertThat(hasColumn(connection, "tagging_run_items", column)).as("tagging_run_items.%s", column).isTrue();
        }
        for (String column : new String[]{"run_id", "oracle_id", "fallback_card_id", "tag_id", "intensity",
                "confidence", "evidence", "status", "reviewed_by", "reviewed_at", "review_note"}) {
            assertThat(hasColumn(connection, "tag_recommendations", column))
                    .as("tag_recommendations.%s", column).isTrue();
        }
        for (String column : new String[]{"run_id", "oracle_id", "fallback_card_id", "suggested_key",
                "explanation", "created_at"}) {
            assertThat(hasColumn(connection, "tagging_vocabulary_gaps", column))
                    .as("tagging_vocabulary_gaps.%s", column).isTrue();
        }
        for (String index : new String[]{"uq_tagging_run_items_oracle", "uq_tagging_run_items_fallback",
                "uq_tag_recommendations_pending_oracle", "uq_tag_recommendations_pending_fallback",
                "idx_tag_recommendations_queue", "idx_tagging_vocabulary_gaps_run"}) {
            assertThat(hasIndex(connection, index)).as("index %s", index).isTrue();
        }
        assertThat(hasConstraint(connection, "ck_tagging_runs_completion")).isTrue();
        assertThat(hasConstraint(connection, "ck_tagging_runs_error_code")).isTrue();
        assertThat(hasConstraint(connection, "ck_tagging_runs_checkpoint")).isTrue();
        assertThat(hasConstraint(connection, "ck_tagging_run_items_identity")).isTrue();
        assertThat(hasConstraint(connection, "ck_tag_recommendations_review_state")).isTrue();
        assertThat(hasConstraint(connection, "ck_tagging_vocabulary_gaps_identity")).isTrue();
        assertThat(hasConstraint(connection, "ck_tagging_vocabulary_gaps_suggested_key")).isTrue();
        assertThat(readInt(connection, """
                SELECT count(*)::int FROM pg_constraint
                WHERE conname IN ('ck_tagging_run_items_identity', 'ck_tag_recommendations_identity',
                                  'ck_tagging_vocabulary_gaps_identity')
                """)).isEqualTo(3);
        assertThat(readInt(connection, """
                SELECT count(*)::int FROM pg_constraint
                WHERE conrelid = 'canonical_card_tag_audit'::regclass
                  AND pg_get_constraintdef(oid) LIKE '%recommendation%'
                """)).isEqualTo(1);
    }

    private static void assertCollectionIntegrity(Connection connection, long userId) throws Exception {
        final long cardId = insertCard(connection, "Collection Smoke Card", false, null);

        execute(connection, """
                INSERT INTO collection_entries(user_id, card_id, finish, condition, language, quantity)
                VALUES (%d, %d, 'nonfoil', 'near_mint', 'en', 2)
                """.formatted(userId, cardId));
        assertThat(countRows(connection, "collection_entries WHERE user_id = " + userId)).isEqualTo(1);

        // Identity is unique per user, printing, finish, condition and language.
        assertThatThrownBy(() -> execute(connection, """
                INSERT INTO collection_entries(user_id, card_id, finish, condition, language, quantity)
                VALUES (%d, %d, 'nonfoil', 'near_mint', 'en', 1)
                """.formatted(userId, cardId))).isInstanceOf(SQLException.class);

        assertThatThrownBy(() -> execute(connection,
                "UPDATE collection_entries SET quantity = 0 WHERE user_id = " + userId))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection,
                "UPDATE collection_entries SET quantity = 10000 WHERE user_id = " + userId))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection,
                "UPDATE collection_entries SET finish = 'shiny' WHERE user_id = " + userId))
                .isInstanceOf(SQLException.class);
        assertThatThrownBy(() -> execute(connection,
                "UPDATE collection_entries SET condition = 'perfect' WHERE user_id = " + userId))
                .isInstanceOf(SQLException.class);

        // The shared trigger refreshes updated_at on every UPDATE.
        execute(connection, "UPDATE collection_entries SET updated_at = TIMESTAMPTZ '2000-01-01 00:00:00+00'"
                + " WHERE user_id = " + userId);
        execute(connection, "UPDATE collection_entries SET quantity = 3 WHERE user_id = " + userId);
        assertThat(readNullableTimestamp(connection,
                "SELECT updated_at FROM collection_entries WHERE user_id = " + userId))
                .isAfter(Timestamp.valueOf("2001-01-01 00:00:00"));

        assertThat(hasIndex(connection, "idx_collection_entries_user")).isTrue();
        assertThat(hasIndex(connection, "idx_collection_entries_user_updated")).isTrue();

        // Removing the printing removes the inventory row.
        execute(connection, "DELETE FROM cards WHERE id = " + cardId);
        assertThat(countRows(connection, "collection_entries WHERE user_id = " + userId)).isZero();
    }

    private static long insertUser(Connection connection) throws Exception {
        String sql = """
                INSERT INTO users(name, username, email, hashed_password)
                VALUES ('Smoke', 'smoke', 'smoke@example.com', 'hash')
                RETURNING id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    private static Timestamp readNullableTimestamp(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getTimestamp(1);
        }
    }

    private static long formatId(Connection connection, String formatName) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM formats WHERE format_name = ?")) {
            statement.setString(1, formatName);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    private static long insertDeck(Connection connection, String name, long formatId, long userId) throws Exception {
        String sql = """
                INSERT INTO decks(deck_name, format_id, user_id)
                VALUES (?, ?, ?)
                RETURNING id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setLong(2, formatId);
            statement.setLong(3, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    private static long insertCard(Connection connection, String name, boolean basicLand, Integer copiesLimit)
            throws Exception {
        String sql = """
                INSERT INTO cards(card_name, cmc, type_line, card_type, rarity, image_url, is_basic_land, copies_limit)
                VALUES (?, 1, 'Creature - Test', 'Creature', 'common', 'https://img', ?, ?)
                RETURNING id
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setBoolean(2, basicLand);
            statement.setObject(3, copiesLimit);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    private static long insertColorIdentityCard(Connection connection, String name, String colorIdentity)
            throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO cards(card_name, cmc, color_identity, type_line, card_type, rarity, card_text, image_url)
                VALUES (?, 1, ?, 'Creature — Test', 'Creature', 'common', '', 'https://img')
                RETURNING id
                """)) {
            statement.setString(1, name);
            statement.setString(2, colorIdentity);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    private static void insertColorIdentity(Connection connection, long cardId, String color) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO card_color_identity(card_id, color) VALUES (?, ?)")) {
            statement.setLong(1, cardId);
            statement.setString(2, color);
            statement.executeUpdate();
        }
    }

    private static void insertLegality(Connection connection, long cardId, long formatId, String status) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO card_legality(card_id, format_id, legality_status) VALUES (?, ?, ?)")) {
            statement.setLong(1, cardId);
            statement.setLong(2, formatId);
            statement.setString(3, status);
            statement.executeUpdate();
        }
    }

    private static void insertDeckCard(Connection connection, long deckId, long cardId, int quantity, String section) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO card_deck(deck_id, card_id, quantity, section) VALUES (?, ?, ?, ?)")) {
            statement.setLong(1, deckId);
            statement.setLong(2, cardId);
            statement.setInt(3, quantity);
            statement.setString(4, section);
            statement.executeUpdate();
        }
    }

    private static void insertDeckCardWithFinish(Connection connection, long deckId, long cardId, int quantity,
            String section, String finish) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO card_deck(deck_id, card_id, quantity, section, finish) VALUES (?, ?, ?, ?, ?)")) {
            statement.setLong(1, deckId);
            statement.setLong(2, cardId);
            statement.setInt(3, quantity);
            statement.setString(4, section);
            statement.setString(5, finish);
            statement.executeUpdate();
        }
    }

    private static void insertDeckCommander(Connection connection, long deckId, long cardId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO deck_commander(deck_id, card_id) VALUES (?, ?)")) {
            statement.setLong(1, deckId);
            statement.setLong(2, cardId);
            statement.executeUpdate();
        }
    }

    private static void insertImportSeen(Connection connection, UUID runId, UUID scryfallId) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO import_seen(run_id, scryfall_id) VALUES (?, ?)")) {
            statement.setObject(1, runId);
            statement.setObject(2, scryfallId);
            statement.executeUpdate();
        }
    }

    private static long countRows(Connection connection, String fromWhere) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM " + fromWhere);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    private static void execute(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.executeUpdate();
        }
    }

    private static long countFormats(Connection connection) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM formats");
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    private static FormatRules readFormat(Connection connection, String formatName) throws Exception {
        String sql = """
                SELECT min_deck_size, max_deck_size, max_sideboard_size, max_copies, singleton, requires_commander,
                       tracks_legality
                FROM formats
                WHERE format_name = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, formatName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertThat(resultSet.next()).as("format %s exists", formatName).isTrue();
                return new FormatRules(
                        resultSet.getInt("min_deck_size"),
                        resultSet.getObject("max_deck_size", Integer.class),
                        resultSet.getObject("max_sideboard_size", Integer.class),
                        resultSet.getInt("max_copies"),
                        resultSet.getBoolean("singleton"),
                        resultSet.getBoolean("requires_commander"),
                        resultSet.getBoolean("tracks_legality"));
            }
        }
    }

    private record FormatRules(int minDeckSize, Integer maxDeckSize, Integer maxSideboardSize,
                               int maxCopies, boolean singleton, boolean requiresCommander,
                               boolean tracksLegality) {
    }

    private static String readString(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getString(1);
        }
    }

    private static Integer readInt(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getObject(1, Integer.class);
        }
    }

    private static boolean readBoolean(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getBoolean(1);
        }
    }

    private static boolean hasIndex(Connection connection, String index) throws Exception {
        String sql = "SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND indexname = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, index);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static String tablePersistence(Connection connection, String table) throws Exception {
        String sql = """
                SELECT c.relpersistence
                FROM pg_class c
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public'
                  AND c.relname = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getString(1);
            }
        }
    }

    private static boolean hasTable(Connection connection, String table) throws Exception {
        String sql = "SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean hasColumn(Connection connection, String table, String column) throws Exception {
        String sql = """
                SELECT 1
                FROM information_schema.columns
                WHERE table_schema = 'public'
                  AND table_name = ?
                  AND column_name = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static String columnType(Connection connection, String table, String column) throws Exception {
        String sql = """
                SELECT udt_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = ? AND column_name = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return resultSet.getString(1);
            }
        }
    }

    private static boolean hasConstraint(Connection connection, String constraint) throws Exception {
        String sql = """
                SELECT 1 FROM pg_constraint constraint_row
                JOIN pg_namespace namespace ON namespace.oid = constraint_row.connamespace
                WHERE namespace.nspname = 'public' AND constraint_row.conname = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, constraint);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean hasTrigger(Connection connection, String table, String trigger) throws Exception {
        String sql = """
                SELECT 1
                FROM pg_trigger t
                JOIN pg_class c ON c.oid = t.tgrelid
                JOIN pg_namespace n ON n.oid = c.relnamespace
                WHERE n.nspname = 'public'
                  AND c.relname = ?
                  AND t.tgname = ?
                  AND NOT t.tgisinternal
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, table);
            statement.setString(2, trigger);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static boolean hasFunction(Connection connection, String function) throws Exception {
        String sql = """
                SELECT 1
                FROM pg_proc p
                JOIN pg_namespace n ON n.oid = p.pronamespace
                WHERE n.nspname = 'public'
                  AND p.proname = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, function);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }
}
