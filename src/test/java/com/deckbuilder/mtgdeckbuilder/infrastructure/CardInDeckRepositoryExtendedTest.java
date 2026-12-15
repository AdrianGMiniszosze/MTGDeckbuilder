package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Card In Deck Repository Extended Tests")
class CardInDeckRepositoryExtendedTest extends PostgresDataJpaTest {

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private CardInDeckRepository cardInDeckRepository;

    private DeckEntity testDeck;
    private CardEntity card1, card2, card3;

    @BeforeEach
    void setUp() {
        // Create test user with all required fields
        UserEntity user = new UserEntity();
        user.setUsername("testuser");
        user.setEmail("test@example.com");
        user.setName("Test User");
        user.setHashedPassword("hashedpassword123");
        user.setCountry("US");
        user.setCreatedAt(LocalDateTime.now());
        entityManager.persist(user);

        // Create test format
        FormatEntity format = FormatEntity.builder()
            .name("Standard")
            .description("Standard format")
            .minDeckSize(60)
            .maxDeckSize(60)
            .maxSideboardSize(15)
            .build();
        entityManager.persist(format);

        // Create test deck
        testDeck = new DeckEntity();
        testDeck.setName("Test Deck");
        testDeck.setDescription("Test deck for repository tests");
        testDeck.setFormatId(format.getId());
        testDeck.setUserId(user.getId());
        testDeck.setCreated(LocalDateTime.now());
        testDeck.setModified(LocalDateTime.now());
        testDeck.setIsPrivate(false);
        entityManager.persist(testDeck);

        // Create test cards
        card1 = createCard("Card 1");
        card2 = createCard("Card 2");
        card3 = createCard("Card 3");

        entityManager.flush();
    }

    private CardEntity createCard(String name) {
        CardEntity card = new CardEntity();
        card.setName(name);
        card.setManaCost("{1}");
        card.setCmc(1);
        card.setColorIdentity("C");
        card.setTypeLine("Artifact");
        card.setCardType("Artifact");
        card.setRarity("common");
        card.setCardText("Test card text");
        card.setImageUrl("http://example.com/image.jpg");
        card.setLanguage("en");
        card.setCollectorNumber("001");
        card.setCopiesLimit(null);
        card.setFoil(false);
        card.setGameChanger(false);
        card.setPromo(false);
        card.setVariation(false);
        entityManager.persist(card);
        return card;
    }

    private void addCardToDeck(CardEntity card, String section, int quantity) {
        addCardToDeck(testDeck, card, section, quantity);
    }

    private void addCardToDeck(DeckEntity deck, CardEntity card, String section, int quantity) {
        CardInDeckEntity cardInDeck = CardInDeckEntity.builder()
            .cardId(card.getId())
            .deckId(deck.getId())
            .quantity(quantity)
            .section(section)
            .build();
        entityManager.persist(cardInDeck);
    }

    private DeckEntity createDeck(String name) {
        DeckEntity deck = new DeckEntity();
        deck.setName(name);
        deck.setUserId(testDeck.getUserId());
        deck.setFormatId(testDeck.getFormatId());
        deck.setCreated(LocalDateTime.now());
        deck.setModified(LocalDateTime.now());
        deck.setIsPrivate(false);
        entityManager.persist(deck);
        return deck;
    }

    @Test
    @DisplayName("Should aggregate section totals for the requested decks only")
    void shouldAggregateSectionTotalsForRequestedDecks() {
        // Given
        DeckEntity second = createDeck("Second Deck");
        DeckEntity third = createDeck("Third Deck");
        addCardToDeck(testDeck, card1, "main", 4);
        addCardToDeck(testDeck, card2, "sideboard", 2);
        addCardToDeck(second, card3, "main", 3);
        addCardToDeck(second, card1, "maybeboard", 1);
        addCardToDeck(third, card2, "main", 9);
        entityManager.flush();

        // When
        final List<CardInDeckRepository.SectionCount> counts = cardInDeckRepository
            .sumQuantitiesByDeckIds(List.of(testDeck.getId(), second.getId()));

        // Then
        final Map<String, Long> totals = counts.stream().collect(Collectors.toMap(
            row -> row.getDeckId() + ":" + row.getSection(),
            CardInDeckRepository.SectionCount::getQuantity));
        assertThat(totals)
            .containsEntry(testDeck.getId() + ":main", 4L)
            .containsEntry(testDeck.getId() + ":sideboard", 2L)
            .containsEntry(second.getId() + ":main", 3L)
            .containsEntry(second.getId() + ":maybeboard", 1L)
            .hasSize(4)
            .doesNotContainKey(third.getId() + ":main");
    }

}
