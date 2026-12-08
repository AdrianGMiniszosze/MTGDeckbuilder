package com.deckbuilder.mtgdeckbuilder.infrastructure.mapper;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardFaceEntity;
import com.deckbuilder.mtgdeckbuilder.model.Card;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Card Entity Mapper Tests")
class CardEntityMapperTest {

    private final CardEntityMapper mapper = Mappers.getMapper(CardEntityMapper.class);

    @Test
    @DisplayName("Should return null when importing a missing entity")
    void shouldReturnNullForMissingEntity() {
        assertThat(this.mapper.toImportModel(null, List.of())).isNull();
    }

    @Test
    @DisplayName("Should keep null faces when the import provides none")
    void shouldKeepNullFaces() {
        final CardEntity entity = new CardEntity();
        entity.setId(1L);
        entity.setName("Delver of Secrets");
        entity.setCmc(1);
        entity.setTypeLine("Creature");
        entity.setCardType("Creature");
        entity.setRarity("common");
        entity.setCardText("");

        assertThat(this.mapper.toImportModel(entity, null).getFaces()).isNull();
    }

    @Test
    @DisplayName("Should default a missing mana cost on a card face")
    void shouldDefaultFaceManaCost() {
        final CardFaceEntity face = new CardFaceEntity();

        this.mapper.applyFaceDefaults(face);

        assertThat(face.getManaCost()).isEmpty();
    }

    @Test
    @DisplayName("Should map Scryfall identity and timestamps from entity to model")
    void shouldMapScryfallIdentityAndTimestampsToModel() {
        final UUID scryfallId = UUID.randomUUID();
        final UUID oracleId = UUID.randomUUID();
        final OffsetDateTime importedAt = OffsetDateTime.parse("2026-09-27T10:00:00Z");
        final OffsetDateTime updatedAt = OffsetDateTime.parse("2026-09-28T10:00:00Z");
        final CardEntity entity = new CardEntity();
        entity.setScryfallId(scryfallId);
        entity.setOracleId(oracleId);
        entity.setLoyalty("3");
        entity.setLayout("split");
        entity.setImportedAt(importedAt);
        entity.setUpdatedAt(updatedAt);

        final Card model = this.mapper.toModel(entity);

        assertThat(model.getScryfallId()).isEqualTo(scryfallId);
        assertThat(model.getOracleId()).isEqualTo(oracleId);
        assertThat(model.getLoyalty()).isEqualTo("3");
        assertThat(model.getLayout()).isEqualTo("split");
        assertThat(model.getImportedAt()).isEqualTo(importedAt);
        assertThat(model.getUpdatedAt()).isEqualTo(updatedAt);
    }

    @Test
    @DisplayName("Should map Scryfall identity and timestamps from model to entity")
    void shouldMapScryfallIdentityAndTimestampsToEntity() {
        final UUID scryfallId = UUID.randomUUID();
        final UUID oracleId = UUID.randomUUID();
        final OffsetDateTime importedAt = OffsetDateTime.parse("2026-09-27T10:00:00Z");
        final OffsetDateTime updatedAt = OffsetDateTime.parse("2026-09-28T10:00:00Z");
        final Card model = Card.builder()
                .scryfallId(scryfallId)
                .oracleId(oracleId)
                .loyalty("3")
                .layout("split")
                .importedAt(importedAt)
                .updatedAt(updatedAt)
                .build();

        final CardEntity entity = this.mapper.toEntity(model);

        assertThat(entity.getScryfallId()).isEqualTo(scryfallId);
        assertThat(entity.getOracleId()).isEqualTo(oracleId);
        assertThat(entity.getLoyalty()).isEqualTo("3");
        assertThat(entity.getLayout()).isEqualTo("split");
        assertThat(entity.getImportedAt()).isEqualTo(importedAt);
        assertThat(entity.getUpdatedAt()).isEqualTo(updatedAt);
    }
}
