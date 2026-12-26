package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.DeckService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckCommanderRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.DeckNotLegalException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidDeckCompositionException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckCommanderEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.Deck;
import com.deckbuilder.mtgdeckbuilder.model.DeckIssueCode;
import com.deckbuilder.mtgdeckbuilder.model.DeckListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckReviewDecision;
import com.deckbuilder.mtgdeckbuilder.model.DeckStatus;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummary;
import com.deckbuilder.mtgdeckbuilder.model.DeckSummaryListResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckValidationResult;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration test using a real PostgreSQL database (via Testcontainers + pgvector image).
 * Previously used H2; migrated to Testcontainers for accurate DB behaviour.
 */
@Transactional
@DisplayName("Deck Service Integration Tests")
class DeckServiceIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private DeckService deckService;

    @Autowired
    private DeckRepository deckRepository;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private FormatRepository formatRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CardInDeckRepository cardInDeckRepository;

    @Autowired
    private DeckCommanderRepository deckCommanderRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private EntityManager entityManager;

    private UserEntity testUser;
    private FormatEntity standardFormat;
    private CardEntity testCard;

    @BeforeEach
    void setUp() {
        // Create test user with all required fields
        testUser = new UserEntity();
        testUser.setUsername("testuser");
        testUser.setEmail("test@example.com");
        testUser.setName("Test User");
        testUser.setHashedPassword("hashedpassword123");
        testUser.setCountry("US");
        testUser.setCreatedAt(LocalDateTime.now());
        testUser = userRepository.save(testUser);
        authenticateAs(new Actor(testUser.getId(), testUser.getUsername(), false));
        // Create test format
        standardFormat = FormatEntity.builder()
                .name("Standard")
                .description("Standard format")
                .minDeckSize(60)
                .maxDeckSize(60)
                .maxSideboardSize(15)
                .build();
        standardFormat = formatRepository.save(standardFormat);

        // Create test card
        testCard = new CardEntity();
        testCard.setName("Lightning Bolt");
        testCard.setManaCost("{R}");
        testCard.setCmc(1);
        testCard.setColorIdentity("R");
        testCard.setTypeLine("Instant");
        testCard.setCardType("Instant");
        testCard.setRarity("common");
        testCard.setCardText("Deal 3 damage to any target.");
        testCard.setImageUrl("http://example.com/lightning-bolt.jpg");
        testCard.setLanguage("en");
        testCard.setCollectorNumber("001");
        testCard.setCopiesLimit(null);
        testCard.setFoil(false);
        testCard.setGameChanger(false);
        testCard.setPromo(false);
        testCard.setVariation(false);
        testCard = cardRepository.save(testCard);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should create deck successfully with H2")
    void shouldCreateDeckSuccessfully() {
        // Given
        String deckName = "Test Lightning Deck";
        String description = "A test deck with Lightning Bolt";

        Deck deck = Deck.builder()
                .name(deckName)
                .description(description)
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .build();

        // When
        Deck createdDeck = deckService.create(deck);

        // Then
        assertThat(createdDeck).isNotNull();
        assertThat(createdDeck.getId()).isNotNull();
        assertThat(createdDeck.getName()).isEqualTo(deckName);
        assertThat(createdDeck.getDescription()).isEqualTo(description);
        assertThat(createdDeck.getUserId()).isEqualTo(testUser.getId());
        assertThat(createdDeck.getFormatId()).isEqualTo(standardFormat.getId());
        assertThat(createdDeck.getCreated()).isNotNull();
        assertThat(createdDeck.getModified()).isNotNull();

        // Verify persistence in database
        DeckEntity savedDeck = deckRepository.findById(createdDeck.getId()).orElseThrow();
        assertThat(savedDeck.getName()).isEqualTo(deckName);
        assertThat(savedDeck.getDescription()).isEqualTo(description);
        assertThat(savedDeck.getUserId()).isEqualTo(testUser.getId());
        assertThat(savedDeck.getFormatId()).isEqualTo(standardFormat.getId());
    }

    @Test
    @DisplayName("Should default new decks to private when is_private is omitted")
    void shouldDefaultNewDecksToPrivate() {
        // Given - no isPrivate, as when the API request omits the field
        Deck deck = Deck.builder()
                .name("Private by default")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .build();

        // When
        Deck createdDeck = deckService.create(deck);

        // Then
        assertThat(createdDeck.getIsPrivate()).isTrue();
        assertThat(deckRepository.findById(createdDeck.getId()).orElseThrow().getIsPrivate()).isTrue();
    }

    @Test
    @DisplayName("Should apply visibility and filters to deck summaries")
    void shouldApplyVisibilityToDeckSummaries() {
        // Given
        final UserEntity other = createUser("otheruser", "other@example.com");
        final DeckEntity publicPublished = createDeckEntity(testUser, "Public published", "published", false);
        final DeckEntity ownDraft = createDeckEntity(testUser, "Own draft", "draft", true);
        final DeckEntity otherPublicPublished = createDeckEntity(other, "Other public published", "published", false);
        final DeckEntity otherPrivateDraft = createDeckEntity(other, "Other private draft", "draft", true);
        addCards(publicPublished, 4, 2);
        addCards(ownDraft, 1, 0);
        addCards(otherPublicPublished, 3, 0);
        addCards(otherPrivateDraft, 2, 0);

        // When
        authenticateAs(null);
        final DeckSummaryListResult anonymous = this.deckService.getSummaryPage(20, 0, null, null, null, null);
        authenticateAs(new Actor(testUser.getId(), "testuser", false));
        final DeckSummaryListResult owner = this.deckService.getSummaryPage(20, 0, null, null, null,
                new Actor(testUser.getId(), "testuser", false));
        authenticateAs(new Actor(999L, "admin", true));
        final DeckSummaryListResult admin = this.deckService.getSummaryPage(20, 0, null, null, null,
                new Actor(999L, "admin", true));
        authenticateAs(null);
        final DeckSummaryListResult otherFiltered = this.deckService.getSummaryPage(20, 0, other.getId(), null, null,
                null);

        // Then
        assertThat(anonymous.getTotalCount()).isEqualTo(2);
        assertThat(anonymous.getDecks()).extracting(DeckSummary::getDeckName)
            .containsExactlyInAnyOrder("Public published", "Other public published");
        assertThat(owner.getTotalCount()).isEqualTo(3);
        assertThat(owner.getDecks()).extracting(DeckSummary::getDeckName)
            .containsExactlyInAnyOrder("Public published", "Own draft", "Other public published");
        assertThat(admin.getTotalCount()).isEqualTo(4);
        assertThat(admin.getDecks()).extracting(DeckSummary::getDeckName)
            .containsExactlyInAnyOrder("Public published", "Own draft", "Other public published",
                "Other private draft");
        assertThat(otherFiltered.getTotalCount()).isEqualTo(1);
        assertThat(otherFiltered.getDecks()).extracting(DeckSummary::getDeckName)
            .containsExactlyInAnyOrder("Other public published");

        final DeckSummary publicSummary = anonymous.getDecks().stream()
            .filter(deck -> deck.getDeckName().equals("Public published"))
            .findFirst().orElseThrow();
        assertThat(publicSummary.getMainCount()).isEqualTo(4);
        assertThat(publicSummary.getSideboardCount()).isEqualTo(2);
        assertThat(publicSummary.getMaybeboardCount()).isZero();
    }

    @Test
    @DisplayName("Should use at most three queries for a summary page")
    void shouldUseAtMostFourQueriesForSummaryPage() {
        // Given - a full page so Spring Data must run the count query too.
        final DeckEntity deck = createDeckEntity(testUser, "Query Deck 0", "published", false);
        for (int i = 1; i < 20; i++) {
            createDeckEntity(testUser, "Query Deck " + i, "published", false);
        }
        addCards(deck, 4, 2);
        cardInDeckRepository.flush();

        final Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        // When
        authenticateAs(new Actor(testUser.getId(), "testuser", false));
        this.deckService.getSummaryPage(20, 0, null, null, null, null);

        // Then: page select + page count + section aggregate + owner usernames.
        assertThat(statistics.getPrepareStatementCount()).as("summary page queries").isEqualTo(4);
    }

    @Test
    @DisplayName("Should include validation counts in pending review summaries")
    void shouldIncludeValidationCountsInPendingSummaries() {
        // Given
        final DeckEntity deck = createDeckEntity(testUser, "Pending invalid", "pending_review", true);
        addCards(deck, 5, 0);
        cardInDeckRepository.flush();

        // When
        authenticateAs(new Actor(999L, "admin", true));
        final DeckSummaryListResult result = this.deckService.getSummaryPage(20, 0, null, null,
                DeckStatus.PENDING_REVIEW, new Actor(1L, "admin", true));

        // Then
        final DeckSummary summary = result.getDecks().stream()
                .filter(item -> item.getId().equals(deck.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(summary.getErrorCount()).isNotNull().isGreaterThan(0);
    }

    @Test
    @DisplayName("Should validate a pending review page with batched queries")
    void shouldValidatePendingPageWithBatchedQueries() {
        // Given - a full page of 20 pending decks in the same format.
        for (int i = 0; i < 20; i++) {
            final DeckEntity deck = createDeckEntity(testUser, "Pending " + i, "pending_review", true);
            addCards(deck, 5, 0);
        }
        cardInDeckRepository.flush();
        final Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        // When
        authenticateAs(new Actor(999L, "admin", true));
        this.deckService.getSummaryPage(20, 0, null, null, DeckStatus.PENDING_REVIEW,
                new Actor(1L, "admin", true));

        // Then: select + count + section aggregate + owners + formats + rows + cards + legality.
        assertThat(statistics.getPrepareStatementCount()).as("pending summary page queries").isEqualTo(8);
    }

    @Test
    @DisplayName("Should filter validation summaries in bounded queries")
    void shouldFilterValidationSummariesInBoundedQueries() {
        for (int i = 0; i < 20; i++) {
            createDeckEntity(testUser, "Filtered " + i, "published", false);
        }
        deckRepository.flush();
        authenticateAs(new Actor(testUser.getId(), "testuser", false));
        final Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        final DeckSummaryListResult result = this.deckService.getSummaryPage(20, 0, null, null,
                DeckStatus.PUBLISHED, null, true, null, false, null);

        assertThat(result.getTotalCount()).isEqualTo(20);
        assertThat(result.getDecks()).hasSize(20);
        assertThat(result.getDecks()).allMatch(summary -> summary.getErrorCount() > 0);
        assertThat(statistics.getPrepareStatementCount()).as("filtered summary queries").isLessThanOrEqualTo(8);
    }

    @Test
    @DisplayName("Should add cards to deck successfully")
    void shouldAddCardsToDeckSuccessfully() {
        // Given - Create a deck first
        Deck deck = Deck.builder()
                .name("Lightning Deck")
                .description("Deck with lightning bolt")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .build();
        deck = deckService.create(deck);

        // When - Add cards to the deck
        Deck updatedDeck = deckService.addCard(deck.getId(), testCard.getId(), 4, "main", null);

        // Then
        assertThat(updatedDeck).isNotNull();
        assertThat(updatedDeck.getId()).isEqualTo(deck.getId());

        // Verify the card was added to the deck via repository
        List<CardInDeckEntity> cardsInDeck = cardInDeckRepository.findByDeckId(deck.getId());
        assertThat(cardsInDeck).hasSize(1);

        CardInDeckEntity addedCard = cardsInDeck.get(0);
        assertThat(addedCard.getCardId()).isEqualTo(testCard.getId());
        assertThat(addedCard.getDeckId()).isEqualTo(deck.getId());
        assertThat(addedCard.getQuantity()).isEqualTo(4);
        assertThat(addedCard.getSection()).isEqualTo("main");
    }

    @Test
    @DisplayName("Should store finishes as separate rows and aggregate copy limits")
    void shouldStoreFinishesAsSeparateRows() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 3, "main", "nonfoil");
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", "foil");

        // When
        final List<CardInDeckEntity> rows = cardInDeckRepository.findByDeckId(deck.getId());
        final Deck updated = deckService.findById(deck.getId()).orElseThrow();
        final DeckValidationResult validation = deckService.validate(deck.getId());

        // Then
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(CardInDeckEntity::getFinish)
                .containsExactlyInAnyOrder("nonfoil", "foil");
        assertThat(updated.getCards()).extracting(Deck.CardInDeck::getFinish)
                .containsExactlyInAnyOrder("nonfoil", "foil");
        assertThat(validation.getErrors()).extracting(issue -> issue.getCode())
                .doesNotContain(DeckIssueCode.MAX_COPIES_EXCEEDED);
    }

    @Test
    @DisplayName("Should remove only the selected finish")
    void shouldRemoveOnlySelectedFinish() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 2, "main", "nonfoil");
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", "foil");

        // When
        deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", "foil");

        // Then
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).singleElement()
                .satisfies(row -> {
                    assertThat(row.getFinish()).isEqualTo("nonfoil");
                    assertThat(row.getQuantity()).isEqualTo(2);
                });
    }

    @Test
    @DisplayName("Should keep a commander while another finish remains")
    void shouldKeepCommanderWhileAnotherFinishRemains() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", "nonfoil");
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", "foil");
        deckCommanderRepository.save(new DeckCommanderEntity(deck.getId(), testCard.getId()));

        // When / Then - one finish removed, the commander stays
        deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", "nonfoil");
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).hasSize(1);

        // When / Then - the last finish removed, the commander goes
        deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", "foil");
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should default an omitted finish to nonfoil")
    void shouldDefaultOmittedFinishToNonfoil() {
        // Given
        final Deck deck = createDeck(casualFormat());

        // When
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);

        // Then
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).singleElement()
                .satisfies(row -> assertThat(row.getFinish()).isEqualTo("nonfoil"));

        // When / Then - removal also defaults to nonfoil
        deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null);
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should reject an unknown finish")
    void shouldRejectUnknownFinish() {
        // Given
        final Deck deck = createDeck(casualFormat());

        // When / Then
        assertThatThrownBy(() -> deckService.addCard(deck.getId(), testCard.getId(), 1, "main", "shiny"))
                .isInstanceOf(InvalidDeckCompositionException.class)
                .hasMessageContaining("Invalid finish");
    }

    @Test
    @DisplayName("Should count finishes in deck and sideboard sizes")
    void shouldCountFinishesInSectionSizes() {
        // Given
        final FormatEntity small = formatRepository.save(FormatEntity.builder()
                .name("Finish Size")
                .description("test")
                .minDeckSize(0)
                .maxDeckSize(2)
                .maxSideboardSize(1)
                .tracksLegality(false)
                .build());
        final Deck deck = createDeck(small);
        final CardEntity sideboardCard = createCard("Sideboard Card", "Instant", "Instant");
        deckService.addCard(deck.getId(), testCard.getId(), 3, "main", "nonfoil");
        deckService.addCard(deck.getId(), sideboardCard.getId(), 2, "sideboard", "nonfoil");

        // When
        final DeckValidationResult validation = deckService.validate(deck.getId());

        // Then
        assertThat(validation.getErrors()).extracting(issue -> issue.getCode())
                .contains(DeckIssueCode.DECK_TOO_LARGE, DeckIssueCode.SIDEBOARD_TOO_LARGE);
    }

    @Test
    @DisplayName("Should preserve finish when replacing deck contents and duplicating")
    void shouldPreserveFinishOnReplaceAndDuplicate() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", "foil");

        // When
        final Deck updated = deckService.update(deck.getId(), deck.toBuilder()
                .cards(List.of(new Deck.CardInDeck(null, testCard.getId(), null, 2, "main", "foil")))
                .build());
        final Deck copy = deckService.duplicate(deck.getId(), null, testUser.getId());

        // Then
        assertThat(updated.getCards()).singleElement()
                .satisfies(card -> {
                    assertThat(card.getFinish()).isEqualTo("foil");
                    assertThat(card.getQuantity()).isEqualTo(2);
                });
        assertThat(copy.getCards()).singleElement()
                .satisfies(card -> assertThat(card.getFinish()).isEqualTo("foil"));
    }

    @Test
    @DisplayName("Should remove cards from deck successfully")
    void shouldRemoveCardsFromDeckSuccessfully() {
        // Given - Create a deck and add cards first
        Deck deck = Deck.builder()
                .name("Lightning Deck")
                .description("Deck with lightning bolt")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .build();
        deck = deckService.create(deck);

        // Add 4 cards
        deckService.addCard(deck.getId(), testCard.getId(), 4, "main", null);

        // When - Remove 2 cards from the deck
        Deck updatedDeck = deckService.removeCard(deck.getId(), testCard.getId(), 2, "main", null);

        // Then
        assertThat(updatedDeck).isNotNull();
        assertThat(updatedDeck.getId()).isEqualTo(deck.getId());

        // Verify the card quantity was updated
        List<CardInDeckEntity> cardsInDeck = cardInDeckRepository.findByDeckId(deck.getId());
        assertThat(cardsInDeck).hasSize(1);

        CardInDeckEntity updatedCard = cardsInDeck.get(0);
        assertThat(updatedCard.getQuantity()).isEqualTo(2); // 4 - 2 = 2
    }

    @Test
    @DisplayName("Should remove all cards when quantity reaches zero")
    void shouldRemoveAllCardsWhenQuantityReachesZero() {
        // Given - Create a deck and add cards first
        Deck deck = Deck.builder()
                .name("Lightning Deck")
                .description("Deck with lightning bolt")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .build();
        deck = deckService.create(deck);

        // Add 3 cards
        deckService.addCard(deck.getId(), testCard.getId(), 3, "main", null);

        // When - Remove all 3 cards from the deck
        Deck updatedDeck = deckService.removeCard(deck.getId(), testCard.getId(), 3, "main", null);

        // Then
        assertThat(updatedDeck).isNotNull();

        // Verify the card was completely removed
        List<CardInDeckEntity> cardsInDeck = cardInDeckRepository.findByDeckId(deck.getId());
        assertThat(cardsInDeck).isEmpty();
    }

    @Test
    @DisplayName("Should remove the last copy and update deck metadata")
    void shouldRemoveLastCopyAndUpdateDeckMetadata() {
        // Given - the controller reloads the deck with its cards before deleting
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        final LocalDateTime before = markModifiedInThePast(deck.getId());

        // When
        final Deck updated = deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null);

        // Then
        assertThat(updated.getCards()).isEmpty();
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
        final DeckEntity stored = deckRepository.findById(deck.getId()).orElseThrow();
        assertThat(stored.getModified()).isAfter(before);
        assertThat(stored.getStatus()).isEqualTo(DeckStatus.DRAFT.getValue());
        assertThat(stored.getPublishedAt()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "sideboard", "maybeboard" })
    @DisplayName("Should remove the last copy from every non-main section")
    void shouldRemoveLastCopyFromNonMainSections(String section) {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, section, null);
        markModifiedInThePast(deck.getId());

        // When
        final Deck updated = deckService.removeCard(deck.getId(), testCard.getId(), 1, section, null);

        // Then
        assertThat(updated.getCards()).isEmpty();
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should delete the row when the requested quantity exceeds the stored one")
    void shouldDeleteRowWhenRequestedQuantityExceedsStored() {
        // Given - removing more than available keeps the current behaviour: the row goes
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 2, "main", null);
        markModifiedInThePast(deck.getId());

        // When
        final Deck updated = deckService.removeCard(deck.getId(), testCard.getId(), 5, "main", null);

        // Then
        assertThat(updated.getCards()).isEmpty();
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should refuse to edit a published deck")
    void shouldRefuseEditingPublishedDeck() {
        // Given - a casual format lets the deck be published
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        deckService.submitForReview(deck.getId());
        authenticateAs(new Actor(99L, "admin", true));
        assertThat(deckService.review(deck.getId(), DeckReviewDecision.APPROVE, null, 99L).getStatus())
                .isEqualTo(DeckStatus.PUBLISHED);

        // When/Then
        assertThatThrownBy(() -> deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null))
                .isInstanceOf(InvalidDeckCompositionException.class)
                .hasMessageContaining("read-only");
        assertThatThrownBy(() -> deckService.setCover(deck.getId(), testCard.getId()))
                .isInstanceOf(InvalidDeckCompositionException.class)
                .hasMessageContaining("read-only");
        final DeckEntity stored = deckRepository.findById(deck.getId()).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(DeckStatus.PUBLISHED.getValue());
    }

    @Test
    @DisplayName("Should drop the commander role when its last copy is removed")
    void shouldDropCommanderRoleWhenLastCopyRemoved() {
        // Given - the card is both a deck row and the declared commander
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        deckCommanderRepository.save(new DeckCommanderEntity(deck.getId(), testCard.getId()));
        markModifiedInThePast(deck.getId());
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).hasSize(1);

        // When
        final Deck updated = deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null);

        // Then - no deck_commander row points at the absent card
        assertThat(updated.getCards()).isEmpty();
        assertThat(updated.getCommanderCardIds()).isEmpty();
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).isEmpty();
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should keep the commander role while copies remain")
    void shouldKeepCommanderRoleWhileCopiesRemain() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 2, "main", null);
        deckCommanderRepository.save(new DeckCommanderEntity(deck.getId(), testCard.getId()));
        markModifiedInThePast(deck.getId());

        // When
        final Deck updated = deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null);

        // Then
        assertThat(updated.getCommanderCardIds()).containsExactly(testCard.getId());
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).hasSize(1);
    }

    @Test
    @DisplayName("Should reject removing the same row twice with a business error")
    void shouldRejectSecondRemovalOfTheSameRow() {
        // Given - the first removal deletes the only copy
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        markModifiedInThePast(deck.getId());
        deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null);

        // When/Then
        assertThatThrownBy(() -> deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null))
                .isInstanceOf(InvalidDeckCompositionException.class)
                .hasMessageContaining("Card not found in deck section");
    }

    @Test
    @DisplayName("Should keep the remaining quantity after a partial add and remove")
    void shouldKeepRemainingQuantityAfterPartialAddAndRemove() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 4, "main", null);
        markModifiedInThePast(deck.getId());

        // When
        final Deck updated = deckService.removeCard(deck.getId(), testCard.getId(), 2, "main", null);

        // Then
        assertThat(updated.getCards()).singleElement()
                .satisfies(card -> assertThat(card.getQuantity()).isEqualTo(2));
        assertThat(cardInDeckRepository.findByDeckId(deck.getId())).singleElement()
                .satisfies(card -> assertThat(card.getQuantity()).isEqualTo(2));
        assertThat(deckRepository.findById(deck.getId()).orElseThrow().getStatus())
                .isEqualTo(DeckStatus.DRAFT.getValue());
    }

    @Test
    @DisplayName("Should derive the cover from the newest non-land main card")
    void shouldDeriveCoverFromNewestNonLandCard() {
        // Given
        final Deck deck = createDeck(casualFormat());
        final CardEntity land = createCard("Forest", "Basic Land — Forest", "Land");
        final CardEntity creature = createCard("Bear", "Creature — Bear", "Creature");

        // When
        deckService.addCard(deck.getId(), land.getId(), 1, "main", null);
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        deckService.addCard(deck.getId(), creature.getId(), 1, "main", null);

        // Then
        final Deck stored = deckService.findById(deck.getId()).orElseThrow();
        assertThat(stored.getCoverCardId()).isEqualTo(creature.getId());
    }

    @Test
    @DisplayName("Should fall back to the first main card when every card is a land")
    void shouldFallBackToFirstCardWhenEveryCardIsLand() {
        // Given
        final Deck deck = createDeck(casualFormat());
        final CardEntity forest = createCard("Forest", "Basic Land — Forest", "Land");
        final CardEntity island = createCard("Island", "Basic Land — Island", "Land");

        // When
        deckService.addCard(deck.getId(), forest.getId(), 1, "main", null);
        deckService.addCard(deck.getId(), island.getId(), 1, "main", null);

        // Then
        assertThat(deckService.findById(deck.getId()).orElseThrow().getCoverCardId())
                .isEqualTo(forest.getId());
    }

    @Test
    @DisplayName("Should keep a manual cover across later card additions")
    void shouldKeepManualCoverAcrossCardChanges() {
        // Given
        final Deck deck = createDeck(casualFormat());
        final CardEntity first = createCard("Bear", "Creature — Bear", "Creature");
        final CardEntity second = createCard("Wolf", "Creature — Wolf", "Creature");
        deckService.addCard(deck.getId(), first.getId(), 1, "main", null);
        deckService.addCard(deck.getId(), second.getId(), 1, "main", null);
        deckService.setCover(deck.getId(), first.getId());

        // When
        final CardEntity third = createCard("Elk", "Creature — Elk", "Creature");
        deckService.addCard(deck.getId(), third.getId(), 1, "main", null);

        // Then
        assertThat(deckService.findById(deck.getId()).orElseThrow().getCoverCardId())
                .isEqualTo(first.getId());

        // Clearing restores the derived cover: the newest main card.
        deckService.setCover(deck.getId(), null);
        assertThat(deckService.findById(deck.getId()).orElseThrow().getCoverCardId())
                .isEqualTo(third.getId());
    }

    @Test
    @DisplayName("Should return a pending deck to draft when the cover changes")
    void shouldReturnPendingDeckToDraftWhenCoverChanges() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        final Deck submitted = deckService.submitForReview(deck.getId());
        assertThat(submitted.getStatus()).isEqualTo(DeckStatus.PENDING_REVIEW);
        assertThat(submitted.getSubmittedAt()).isNotNull();

        // When
        final Deck updated = deckService.setCover(deck.getId(), testCard.getId());

        // Then
        assertThat(updated.getStatus()).isEqualTo(DeckStatus.DRAFT);
        assertThat(updated.getSubmittedAt()).isNull();
        assertThat(updated.getCoverCardId()).isEqualTo(testCard.getId());
        assertThat(deckRepository.findById(deck.getId()).orElseThrow().isCoverManual()).isTrue();
    }

    @Test
    @DisplayName("Should keep the review state when a deck is moved to a folder")
    void shouldKeepStatusWhenMovingToFolderDuringReview() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        deckService.submitForReview(deck.getId());

        // When
        final Deck updated = deckService.moveToFolder(deck.getId(), null);

        // Then
        assertThat(updated.getStatus()).isEqualTo(DeckStatus.PENDING_REVIEW);
        assertThat(updated.getSubmittedAt()).isNotNull();
    }

    @Test
    @DisplayName("Should reject a cover card outside the deck")
    void shouldRejectCoverOutsideDeck() {
        // Given
        final Deck deck = createDeck(casualFormat());
        final CardEntity other = createCard("Elk", "Creature — Elk", "Creature");

        // When/Then
        assertThatThrownBy(() -> deckService.setCover(deck.getId(), other.getId()))
                .isInstanceOf(InvalidDeckCompositionException.class)
                .hasMessageContaining("Cover card must belong to the deck");
    }

    @Test
    @DisplayName("Should clear the cover when the last main card is removed")
    void shouldClearCoverWhenLastCardIsRemoved() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        assertThat(deckService.findById(deck.getId()).orElseThrow().getCoverCardId())
                .isEqualTo(testCard.getId());

        // When
        deckService.removeCard(deck.getId(), testCard.getId(), 1, "main", null);

        // Then
        assertThat(deckService.findById(deck.getId()).orElseThrow().getCoverCardId()).isNull();
    }

    @Test
    @DisplayName("Should expose the art crop on deck rows and summaries")
    void shouldExposeArtCropOnDeckRowsAndSummaries() {
        // Given
        testCard.setArtCropUrl("https://example.com/lightning-art.jpg");
        testCard = cardRepository.saveAndFlush(testCard);
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);

        // When - a fresh persistence context mirrors a new request
        cardInDeckRepository.flush();
        entityManager.flush();
        entityManager.clear();
        final Deck stored = deckService.findById(deck.getId()).orElseThrow();
        final DeckSummaryListResult summaries = deckService.getSummaryPage(20, 0, null, null, null,
                new Actor(testUser.getId(), "testuser", false));
        final DeckListResult decks = deckService.getAllPage(20, 0, null, null, null,
                new Actor(testUser.getId(), "testuser", false));
        final DeckSummary summary = summaries.getDecks().stream()
                .filter(row -> row.getId().equals(deck.getId())).findFirst().orElseThrow();
        final Deck listed = decks.getDecks().stream()
                .filter(row -> row.getId().equals(deck.getId())).findFirst().orElseThrow();

        // Then
        assertThat(stored.getCards()).singleElement()
                .satisfies(card -> assertThat(card.getArtCropUrl())
                        .isEqualTo("https://example.com/lightning-art.jpg"));
        assertThat(summary.getCoverCardId()).isEqualTo(testCard.getId());
        assertThat(summary.getCoverArtCropUrl()).isEqualTo("https://example.com/lightning-art.jpg");
        assertThat(listed.getCoverArtCropUrl()).isEqualTo("https://example.com/lightning-art.jpg");
    }

    @Test
    @DisplayName("Should derive the duplicate cover instead of copying a manual source cover")
    void shouldDeriveDuplicateCoverFromCopiedCards() {
        final Deck source = createDeck(casualFormat());
        final CardEntity land = createCard("Forest", "Basic Land — Forest", "Land");
        deckService.addCard(source.getId(), testCard.getId(), 1, "main", null);
        deckService.addCard(source.getId(), land.getId(), 1, "main", null);
        deckService.setCover(source.getId(), land.getId());

        assertThat(deckRepository.findById(source.getId()).orElseThrow().isCoverManual()).isTrue();
        final Deck duplicate = deckService.duplicate(source.getId(), null, testUser.getId());

        assertThat(duplicate.getCoverCardId()).isEqualTo(testCard.getId());
        assertThat(deckRepository.findById(duplicate.getId()).orElseThrow().isCoverManual()).isFalse();
    }

    @Test
    @DisplayName("Should preserve added_at when a PUT replaces the deck contents")
    void shouldPreserveAddedAtWhenReplacingContents() {
        // Given
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        final LocalDateTime pinned = LocalDateTime.of(2020, 1, 1, 0, 0);
        final CardInDeckEntity row = cardInDeckRepository.findByDeckId(deck.getId()).getFirst();
        row.setAddedAt(pinned);
        cardInDeckRepository.saveAndFlush(row);

        // When - a full replace with the same card
        deckService.update(deck.getId(), deck.toBuilder()
                .cards(List.of(new Deck.CardInDeck(null, testCard.getId(), null, 2, "main", null)))
                .build());

        // Then
        final CardInDeckEntity replaced = cardInDeckRepository.findByDeckId(deck.getId()).getFirst();
        assertThat(replaced.getQuantity()).isEqualTo(2);
        assertThat(replaced.getAddedAt()).isEqualTo(pinned);
    }

    @Test
    @DisplayName("Should handle multiple cards in different sections")
    void shouldHandleMultipleCardsInDifferentSections() {
        // Given - Create a deck first
        Deck deck = Deck.builder()
                .name("Mixed Deck")
                .description("Deck with cards in main and sideboard")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .build();
        deck = deckService.create(deck);

        // When - Add cards to different sections
        deckService.addCard(deck.getId(), testCard.getId(), 3, "main", null);
        deckService.addCard(deck.getId(), testCard.getId(), 1, "sideboard", null);

        // Then
        List<CardInDeckEntity> cardsInDeck = cardInDeckRepository.findByDeckId(deck.getId());
        assertThat(cardsInDeck).hasSize(2);

        // Verify main deck card
        CardInDeckEntity mainCard = cardsInDeck.stream()
                .filter(c -> c.getSection().equals("main"))
                .findFirst()
                .orElseThrow();
        assertThat(mainCard.getQuantity()).isEqualTo(3);

        // Verify sideboard card
        CardInDeckEntity sideboardCard = cardsInDeck.stream()
                .filter(c -> c.getSection().equals("sideboard"))
                .findFirst()
                .orElseThrow();
        assertThat(sideboardCard.getQuantity()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should submit, approve and return a deck to draft")
    void shouldPublishAndUnpublishDeck() {
        // Given - casual format: no legality, no size rules, 4 copies max
        Deck deck = createDeck(casualFormat());
        assertThat(deck.getStatus()).isEqualTo(DeckStatus.DRAFT);
        deckService.addCard(deck.getId(), testCard.getId(), 4, "main", null);

        // When
        Deck submitted = deckService.submitForReview(deck.getId());

        // Then
        assertThat(submitted.getStatus()).isEqualTo(DeckStatus.PENDING_REVIEW);
        assertThat(submitted.getSubmittedAt()).isNotNull();

        // When
        authenticateAs(new Actor(99L, "admin", true));
        Deck published = deckService.review(deck.getId(), DeckReviewDecision.APPROVE, "Fine", 99L);

        // Then
        assertThat(published.getStatus()).isEqualTo(DeckStatus.PUBLISHED);
        DeckEntity publishedEntity = deckRepository.findById(deck.getId()).orElseThrow();
        assertThat(publishedEntity.getStatus()).isEqualTo("published");
        assertThat(publishedEntity.getPublishedAt()).isNotNull();
        assertThat(publishedEntity.getSubmittedAt()).isNull();
        assertThat(publishedEntity.getReviewedBy()).isEqualTo(99L);
        assertThat(publishedEntity.getIsPrivate()).isFalse();

        // When
        Deck draft = deckService.unpublish(deck.getId());

        // Then
        assertThat(draft.getStatus()).isEqualTo(DeckStatus.DRAFT);
        DeckEntity draftEntity = deckRepository.findById(deck.getId()).orElseThrow();
        assertThat(draftEntity.getStatus()).isEqualTo("draft");
        assertThat(draftEntity.getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("Should reject submitting an illegal deck and keep it draft")
    void shouldRejectPublishingIllegalDeck() {
        // Given - 5 copies exceed the format's 4-copy limit
        Deck deck = createDeck(casualFormat());
        cardInDeckRepository.save(CardInDeckEntity.builder()
                .deckId(deck.getId())
                .cardId(testCard.getId())
                .quantity(5)
                .section("main")
                .build());

        // When/Then
        assertThatThrownBy(() -> deckService.submitForReview(deck.getId()))
                .isInstanceOf(DeckNotLegalException.class)
                .satisfies(exception -> {
                    DeckValidationResult validation = ((DeckNotLegalException) exception).getValidation();
                    assertThat(validation.getErrors()).hasSize(1);
                    assertThat(validation.getErrors().getFirst().getCode())
                            .isEqualTo(DeckIssueCode.MAX_COPIES_EXCEEDED);
                });

        DeckEntity entity = deckRepository.findById(deck.getId()).orElseThrow();
        assertThat(entity.getStatus()).isEqualTo("draft");
        assertThat(entity.getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("Should merge repeated card additions for the same finish")
    void shouldMergeRepeatedCardAdditions() {
        final Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);
        deckService.addCard(deck.getId(), testCard.getId(), 1, "main", null);

        final List<CardInDeckEntity> rows = cardInDeckRepository.findByDeckId(deck.getId());
        assertThat(rows).singleElement().satisfies(row -> assertThat(row.getQuantity()).isEqualTo(2));
    }

    @Test
    @DisplayName("Should reject lifecycle and edit operations on missing decks")
    void shouldRejectOperationsOnMissingDecks() {
        authenticateAs(new Actor(99L, "admin", true));
        assertThatThrownBy(() -> deckService.review(999999L, DeckReviewDecision.APPROVE, null, 1L))
            .isInstanceOf(DeckNotFoundException.class);
        assertThatThrownBy(() -> deckService.unpublish(999999L)).isInstanceOf(DeckNotFoundException.class);
        assertThatThrownBy(() -> deckService.moveToFolder(999999L, null)).isInstanceOf(DeckNotFoundException.class);
        assertThatThrownBy(() -> deckService.setCover(999999L, null)).isInstanceOf(DeckNotFoundException.class);
    }

    @Test
    @DisplayName("Should reject a pending deck and return it to draft with the note")
    void shouldRejectPendingDeck() {
        // Given
        Deck deck = createDeck(casualFormat());
        deckService.addCard(deck.getId(), testCard.getId(), 4, "main", null);
        deckService.submitForReview(deck.getId());

        // When
        authenticateAs(new Actor(99L, "admin", true));
        Deck rejected = deckService.review(deck.getId(), DeckReviewDecision.REJECT, "Mana base", 99L);

        // Then
        assertThat(rejected.getStatus()).isEqualTo(DeckStatus.DRAFT);
        assertThat(rejected.getReviewNote()).isEqualTo("Mana base");
        assertThat(rejected.getSubmittedAt()).isNull();
        assertThat(deckRepository.findById(deck.getId()).orElseThrow().getPublishedAt()).isNull();
    }

    @Test
    @DisplayName("Should return the diagnosis without throwing")
    void shouldReturnDiagnosis() {
        // Given - illegal deck, but validate never throws
        Deck deck = createDeck(casualFormat());
        cardInDeckRepository.save(CardInDeckEntity.builder()
                .deckId(deck.getId())
                .cardId(testCard.getId())
                .quantity(5)
                .section("main")
                .build());

        // When
        DeckValidationResult result = deckService.validate(deck.getId());

        // Then
        assertThat(result.getDeckId()).isEqualTo(deck.getId());
        assertThat(result.getStatus()).isEqualTo(DeckStatus.DRAFT);
        assertThat(result.getErrors()).hasSize(1);
        assertThat(result.getErrors().getFirst().getCode()).isEqualTo(DeckIssueCode.MAX_COPIES_EXCEEDED);
    }

    @Test
    @DisplayName("Should persist, replace and clear commanders")
    void shouldPersistCommanders() {
        // Given
        CardEntity partner = createCard("Regna, the Redeemer", "Legendary Creature — Angel", "Creature");

        // When
        Deck deck = deckService.create(Deck.builder()
                .name("Commander Deck")
                .description("Partner pair")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .cards(List.of(
                        new Deck.CardInDeck(null, testCard.getId(), null, 1, "main", null),
                        new Deck.CardInDeck(null, partner.getId(), null, 1, "main", null)))
                .commanderCardIds(List.of(testCard.getId(), partner.getId()))
                .build());

        // Then
        assertThat(deck.getCommanderCardIds()).containsExactly(testCard.getId(), partner.getId());
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).hasSize(2);

        // Replacing keeps only the new selection, even when an id is kept.
        Deck replaced = deckService.update(deck.getId(),
                deck.toBuilder().commanderCardIds(List.of(partner.getId())).build());
        assertThat(replaced.getCommanderCardIds()).containsExactly(partner.getId());

        // Omitting the field preserves the current selection.
        Deck preserved = deckService.update(deck.getId(),
                deck.toBuilder().name("Renamed").commanderCardIds(null).build());
        assertThat(preserved.getCommanderCardIds()).containsExactly(partner.getId());

        // Sending an empty list clears it.
        Deck cleared = deckService.update(deck.getId(), deck.toBuilder().commanderCardIds(List.of()).build());
        assertThat(cleared.getCommanderCardIds()).isEmpty();
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should clear commander markers when replacement removes the card")
    void shouldClearRemovedCommanderWhenReplacingContents() {
        final Deck deck = deckService.create(Deck.builder()
                .name("Commander Deck")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .cards(List.of(new Deck.CardInDeck(null, testCard.getId(), null, 1, "main", null)))
                .commanderCardIds(List.of(testCard.getId()))
                .build());
        final CardEntity replacement = createCard("Replacement", "Creature — Human", "Creature");

        final Deck updated = deckService.update(deck.getId(), deck.toBuilder()
                .cards(List.of(new Deck.CardInDeck(null, replacement.getId(), null, 1, "main", null)))
                .commanderCardIds(null)
                .build());

        assertThat(updated.getCommanderCardIds()).isEmpty();
        assertThat(deckCommanderRepository.findByDeckId(deck.getId())).isEmpty();
    }

    @Test
    @DisplayName("Should reject a commander missing from replacement main deck")
    void shouldRejectCommanderMissingFromReplacementContents() {
        final Deck deck = deckService.create(Deck.builder()
                .name("Commander Deck")
                .userId(testUser.getId())
                .formatId(standardFormat.getId())
                .isPrivate(false)
                .cards(List.of(new Deck.CardInDeck(null, testCard.getId(), null, 1, "main", null)))
                .commanderCardIds(List.of(testCard.getId()))
                .build());
        final CardEntity replacement = createCard("Replacement", "Creature — Human", "Creature");

        assertThatThrownBy(() -> deckService.update(deck.getId(), deck.toBuilder()
                .cards(List.of(new Deck.CardInDeck(null, replacement.getId(), null, 1, "main", null)))
                .commanderCardIds(List.of(testCard.getId()))
                .build()))
                .isInstanceOf(InvalidDeckCompositionException.class)
                .hasMessageContaining("Commander card must be in the main deck");

        assertThat(deckService.findById(deck.getId()).orElseThrow().getCards())
                .extracting(Deck.CardInDeck::getCardId)
                .containsExactly(testCard.getId());
        assertThat(deckCommanderRepository.findByDeckId(deck.getId()))
                .extracting(DeckCommanderEntity::getCardId)
                .containsExactly(testCard.getId());
    }

    @Test
    @DisplayName("Should preserve privacy when an update omits is_private")
    void shouldPreservePrivacyWhenUpdateOmitsIt() {
        // Given
        Deck deck = createDeck(casualFormat());

        // When - the contract makes is_private optional
        Deck updated = deckService.update(deck.getId(),
                deck.toBuilder().name("Renamed").isPrivate(null).build());

        // Then - the column is NOT NULL and the stored value survives
        assertThat(updated.getIsPrivate()).isFalse();
        assertThat(deckRepository.findById(deck.getId()).orElseThrow().getIsPrivate()).isFalse();
    }

    /**
     * Pins the deck timestamp to the past, commits the setup and reloads the
     * deck with its cards. This mirrors the controller, which reads the deck
     * (initializing the {@code cards} collection) before the mutation.
     */
    private LocalDateTime markModifiedInThePast(Long deckId) {
        final DeckEntity stored = deckRepository.findById(deckId).orElseThrow();
        final LocalDateTime past = LocalDateTime.of(2020, 1, 1, 0, 0);
        stored.setModified(past);
        deckRepository.saveAndFlush(stored);
        entityManager.clear();
        deckService.findById(deckId).orElseThrow();
        return past;
    }

    private UserEntity createUser(String username, String email) {
        UserEntity user = new UserEntity();
        user.setUsername(username);
        user.setEmail(email);
        user.setName("Other User");
        user.setHashedPassword("hashedpassword123");
        user.setCountry("US");
        user.setCreatedAt(LocalDateTime.now());
        return userRepository.save(user);
    }

    private DeckEntity createDeckEntity(UserEntity owner, String name, String status, boolean isPrivate) {
        DeckEntity deck = new DeckEntity();
        deck.setName(name);
        deck.setUserId(owner.getId());
        deck.setFormatId(standardFormat.getId());
        deck.setStatus(status);
        deck.setIsPrivate(isPrivate);
        deck.setCreated(LocalDateTime.now());
        deck.setModified(LocalDateTime.now());
        return deckRepository.save(deck);
    }

    private void addCards(DeckEntity deck, int main, int sideboard) {
        cardInDeckRepository.save(CardInDeckEntity.builder()
            .deckId(deck.getId())
            .cardId(testCard.getId())
            .quantity(main)
            .section("main")
            .build());
        if (sideboard > 0) {
            cardInDeckRepository.save(CardInDeckEntity.builder()
                .deckId(deck.getId())
                .cardId(testCard.getId())
                .quantity(sideboard)
                .section("sideboard")
                .build());
        }
    }

    private CardEntity createCard(String name, String typeLine, String cardType) {
        CardEntity card = new CardEntity();
        card.setName(name);
        card.setManaCost("{0}");
        card.setCmc(1);
        card.setColorIdentity("W");
        card.setTypeLine(typeLine);
        card.setCardType(cardType);
        card.setRarity("mythic");
        card.setCardText("Test commander");
        card.setImageUrl("http://example.com/commander.jpg");
        card.setLanguage("en");
        card.setCollectorNumber("999");
        card.setCopiesLimit(null);
        card.setFoil(false);
        card.setGameChanger(false);
        card.setPromo(false);
        card.setVariation(false);
        return cardRepository.save(card);
    }

    private FormatEntity casualFormat() {
        return formatRepository.save(FormatEntity.builder()
                .name("Casual Test")
                .description("No format rules")
                .minDeckSize(0)
                .maxCopies(4)
                .tracksLegality(false)
                .build());
    }

    private Deck createDeck(FormatEntity format) {
        return deckService.create(Deck.builder()
                .name("Lifecycle Deck")
                .description("Lifecycle test")
                .userId(testUser.getId())
                .formatId(format.getId())
                .isPrivate(false)
                .build());
    }

    private static void authenticateAs(Actor actor) {
        if (actor == null) {
            SecurityContextHolder.clearContext();
            return;
        }
        final var context = SecurityContextHolder.createEmptyContext();
        final Jwt jwt = Jwt.withTokenValue("integration-test")
                .header("alg", "none")
                .subject(actor.username())
                .claim("uid", actor.userId())
                .claim("role", actor.admin() ? "ADMIN" : "USER")
                .build();
        context.setAuthentication(new JwtAuthenticationToken(jwt,
                List.of(new SimpleGrantedAuthority(actor.admin() ? "ROLE_ADMIN" : "ROLE_USER"))));
        SecurityContextHolder.setContext(context);
    }
}
