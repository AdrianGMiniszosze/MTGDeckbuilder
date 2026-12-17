package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JPA lifecycle callbacks fill the audit columns before insert/update; the
 * defaults must not overwrite a value the caller already set.
 */
@DisplayName("Entity Lifecycle Tests")
class EntityLifecycleTest {

    @Test
    @DisplayName("Should fill both user timestamps on insert")
    void shouldFillUserTimestampsOnInsert() {
        final UserEntity user = new UserEntity();

        user.onCreate();

        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("Should keep the user creation date when it is already set")
    void shouldKeepUserCreatedAt() {
        final UserEntity user = new UserEntity();
        final LocalDateTime original = LocalDateTime.of(2020, 1, 1, 10, 0);
        user.setCreatedAt(original);

        user.onCreate();

        assertThat(user.getCreatedAt()).isEqualTo(original);
        assertThat(user.getUpdatedAt()).isAfter(original);
    }

    @Test
    @DisplayName("Should refresh the user update timestamp")
    void shouldRefreshUserUpdatedAt() {
        final UserEntity user = new UserEntity();
        final LocalDateTime original = LocalDateTime.of(2020, 1, 1, 10, 0);
        user.setUpdatedAt(original);

        user.onUpdate();

        assertThat(user.getUpdatedAt()).isAfter(original);
    }

    @Test
    @DisplayName("Should fill the card tag creation date on insert")
    void shouldFillCardTagCreatedAt() {
        final CardTagEntity tag = CardTagEntity.builder().cardId(1L).tagId(2L).weight(1.0).confidence(1.0)
                .source("test").build();

        tag.onCreate();

        assertThat(tag.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("Should keep the card tag creation date when it is already set")
    void shouldKeepCardTagCreatedAt() {
        final CardTagEntity tag = CardTagEntity.builder().cardId(1L).tagId(2L).weight(1.0).confidence(1.0)
                .source("test").build();
        final LocalDateTime original = LocalDateTime.of(2020, 1, 1, 10, 0);
        tag.setCreatedAt(original);

        tag.onCreate();

        assertThat(tag.getCreatedAt()).isEqualTo(original);
    }

    @Test
    @DisplayName("Should fill both collection timestamps on insert and keep an existing creation date")
    void shouldFillCollectionTimestamps() {
        final CollectionEntryEntity entry = new CollectionEntryEntity();

        entry.onCreate();

        assertThat(entry.getCreatedAt()).isNotNull();
        assertThat(entry.getUpdatedAt()).isNotNull();

        final LocalDateTime original = LocalDateTime.of(2020, 1, 1, 10, 0);
        entry.setCreatedAt(original);
        entry.onCreate();

        assertThat(entry.getCreatedAt()).isEqualTo(original);
    }

    @Test
    @DisplayName("Should default a missing deck version on insert")
    void shouldDefaultDeckVersionOnInsert() {
        final DeckEntity deck = new DeckEntity();
        deck.setName("Deck");
        deck.setFormatId(1L);
        deck.setUserId(1L);
        deck.setVersion(null);

        deck.onCreate();

        assertThat(deck.getVersion()).isEqualTo(1L);
        assertThat(deck.getStatus()).isEqualTo("draft");
        assertThat(deck.getIsPrivate()).isTrue();
    }

    @Test
    @DisplayName("Should default an omitted card finish and added timestamp on insert")
    void shouldDefaultCardInDeckLifecycleValues() {
        final CardInDeckEntity entry = CardInDeckEntity.builder().cardId(1L).deckId(2L).quantity(1)
                .section("main").finish(null).build();

        entry.onCreate();

        assertThat(entry.getAddedAt()).isNotNull();
        assertThat(entry.getFinish()).isEqualTo("nonfoil");
    }

    @Test
    @DisplayName("Should refresh the collection update timestamp")
    void shouldRefreshCollectionUpdatedAt() {
        final CollectionEntryEntity entry = new CollectionEntryEntity();
        final java.time.OffsetDateTime original = java.time.OffsetDateTime.of(2020, 1, 1, 10, 0, 0, 0,
                java.time.ZoneOffset.UTC);
        entry.setUpdatedAt(original);

        entry.onUpdate();

        assertThat(entry.getUpdatedAt()).isAfter(original);
    }
}
