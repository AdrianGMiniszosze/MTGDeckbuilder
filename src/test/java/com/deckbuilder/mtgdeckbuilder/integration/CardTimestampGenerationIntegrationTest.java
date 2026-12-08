package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CardTimestampGenerationIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void configureDatabaseGeneratedTimestamps() {
        jdbcTemplate.execute("ALTER TABLE cards ALTER COLUMN imported_at SET DEFAULT CURRENT_TIMESTAMP");
        jdbcTemplate.execute("ALTER TABLE cards ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP");
        jdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION set_cards_updated_at()
                RETURNS TRIGGER AS $$
                BEGIN
                    NEW.updated_at = OLD.updated_at + INTERVAL '1 second';
                    RETURN NEW;
                END;
                $$ LANGUAGE plpgsql
                """);
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS trg_cards_updated_at ON cards");
        jdbcTemplate.execute("""
                CREATE TRIGGER trg_cards_updated_at
                BEFORE UPDATE ON cards
                FOR EACH ROW
                EXECUTE FUNCTION set_cards_updated_at()
                """);
    }

    @Test
    void returnsDatabaseGeneratedTimestampsAfterCreateAndUpdate() {
        final UUID scryfallId = UUID.randomUUID();
        final UUID oracleId = UUID.randomUUID();
        CardEntity card = card("Generated Timestamp Test", scryfallId, oracleId, "Test text");
        card = cardRepository.saveAndFlush(card);

        assertThat(card.getImportedAt()).isNotNull();
        assertThat(card.getUpdatedAt()).isNotNull();

        card.setName("Generated Timestamp Test Updated");
        card.setCardText("Updated test text");
        final CardEntity updated = cardRepository.saveAndFlush(card);

        assertThat(updated.getScryfallId()).isEqualTo(scryfallId);
        assertThat(updated.getOracleId()).isEqualTo(oracleId);
        assertThat(updated.getImportedAt()).isEqualTo(card.getImportedAt());
        assertThat(updated.getUpdatedAt()).isAfter(card.getUpdatedAt());
        assertThat(updated.getUpdatedAt()).isEqualTo(readUpdatedAt(card.getId()));
    }

    private static CardEntity card(String name, UUID scryfallId, UUID oracleId, String text) {
        final CardEntity card = new CardEntity();
        card.setName(name);
        card.setManaCost("{1}{G}");
        card.setCmc(2);
        card.setTypeLine("Creature — Test");
        card.setCardType("Creature");
        card.setRarity("common");
        card.setCardText(text);
        card.setImageUrl("https://example.test/card");
        card.setLanguage("en");
        card.setFoil(false);
        card.setGameChanger(false);
        card.setScryfallId(scryfallId);
        card.setOracleId(oracleId);
        return card;
    }

    private OffsetDateTime readUpdatedAt(Long cardId) {
        return jdbcTemplate.queryForObject(
                "SELECT updated_at FROM cards WHERE id = ?",
                (resultSet, rowNumber) -> resultSet.getObject(1, OffsetDateTime.class),
                cardId);
    }
}
