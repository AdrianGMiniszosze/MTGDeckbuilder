package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardInDeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.DeckRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.UserRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardInDeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.DeckEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.UserEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.JwtService;
import com.deckbuilder.mtgdeckbuilder.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Deck summaries HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class DeckSummariesHttpIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DeckRepository deckRepository;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CardInDeckRepository cardInDeckRepository;

    @Autowired
    private FormatRepository formatRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    private UserEntity owner;
    private UserEntity other;
    private FormatEntity format;
    private DeckEntity ownerDraft;
    private DeckEntity ownerPublished;
    private CardEntity cover;

    @BeforeEach
    void setUp() {
        this.owner = saveUser("owner", "owner@example.com");
        this.other = saveUser("other", "other@example.com");
        this.format = this.formatRepository.save(FormatEntity.builder()
            .name("Summary Format").description("Fixture").minDeckSize(0).maxCopies(4).build());
        this.cover = this.cardRepository.save(card("Cover Card", "https://example.test/cover-crop.jpg"));

        this.ownerDraft = deck("Owner draft", this.owner, "draft", true);
        addCards(this.ownerDraft, 4, 2, 1);
        this.ownerPublished = deck("Owner published", this.owner, "published", false);
        addCards(this.ownerPublished, 3, 0, 0);
        final DeckEntity otherPublished = deck("Other published", this.other, "published", false);
        addCards(otherPublished, 2, 0, 0);
        this.entityManager.clear();
    }

    @Test
    @DisplayName("Should list every published public deck for anonymous callers")
    void shouldListVisibleDecksAnonymously() throws Exception {
        this.mockMvc.perform(get("/decks/summaries"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2))
            .andExpect(jsonPath("$.decks", hasSize(2)))
            .andExpect(jsonPath("$.decks[*].deck_name",
                containsInAnyOrder("Owner published", "Other published")));
    }

    @Test
    @DisplayName("Should clamp huge page numbers for deck lists and summaries")
    void shouldClampHugePageNumbersForDeckLists() throws Exception {
        final String hugePage = String.valueOf(Integer.MAX_VALUE);
        this.mockMvc.perform(get("/decks").param("pagesize", "100").param("pagenumber", hugePage))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks", hasSize(0)))
            .andExpect(jsonPath("$.page_info.current_page").value(10_000));

        this.mockMvc.perform(get("/decks/summaries").param("pagesize", "100").param("pagenumber", hugePage))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks", hasSize(0)))
            .andExpect(jsonPath("$.page_info.current_page").value(10_000));
    }

    @Test
    @DisplayName("Should hide a published private deck from anonymous and other users")
    void shouldHidePublishedPrivateDeck() throws Exception {
        final DeckEntity hidden = deck("Other hidden published", this.other, "published", true);
        addCards(hidden, 1, 0, 0);
        this.entityManager.flush();
        this.entityManager.clear();

        this.mockMvc.perform(get("/decks/summaries"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks[*].deck_name",
                org.hamcrest.Matchers.not(hasItem("Other hidden published"))));
        this.mockMvc.perform(get("/decks/summaries").header("Authorization", bearer(this.other)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks[*].deck_name", hasItem("Other hidden published")));
        this.mockMvc.perform(get("/decks/{id}", hidden.getId()))
            .andExpect(status().isNotFound());
        this.mockMvc.perform(get("/decks/{id}", hidden.getId()).header("Authorization", bearer(this.other)))
            .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Should filter the owner's drafts and return counts and page info")
    void shouldFilterOwnerDraftsWithCounts() throws Exception {
        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("status", "draft")
                .param("pagesize", "1")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Owner draft"))
            .andExpect(jsonPath("$.decks[0].status").value("draft"))

            .andExpect(jsonPath("$.decks[0].format").value(this.format.getId().intValue()))
            .andExpect(jsonPath("$.decks[0].main_count").value(4))
            .andExpect(jsonPath("$.decks[0].sideboard_count").value(2))
            .andExpect(jsonPath("$.decks[0].maybeboard_count").value(1))
            .andExpect(jsonPath("$.page_info.page_size").value(1))
            .andExpect(jsonPath("$.page_info.total_pages").value(1));
    }

    @Test
    @DisplayName("Should hide another user's drafts from a user_id query")
    void shouldHideForeignDrafts() throws Exception {
        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .header("Authorization", bearer(this.other)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Owner published"));
    }

    @Test
    @DisplayName("Should filter decks by literal case-insensitive name and paginate")
    void shouldFilterByNameLiterally() throws Exception {
        deck("Alpha 100%", this.owner, "draft", true);
        deck("Alpha 100X", this.owner, "draft", true);
        deck("Beta_one", this.owner, "draft", true);
        deck("Beta\\one", this.owner, "draft", true);

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "ALPHA")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2))
            .andExpect(jsonPath("$.decks[*].deck_name",
                containsInAnyOrder("Alpha 100%", "Alpha 100X")));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "100%")
                .param("pagesize", "1")
                .param("pagenumber", "0")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks", hasSize(1)))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Alpha 100%"));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "alpha")
                .param("pagesize", "1")
                .param("pagenumber", "1")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2))
            .andExpect(jsonPath("$.decks", hasSize(1)))
            .andExpect(jsonPath("$.page_info.current_page").value(1))
            .andExpect(jsonPath("$.page_info.total_pages").value(2));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "beta_")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Beta_one"));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "Beta\\")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Beta\\one"));

        this.mockMvc.perform(get("/decks")
                .param("user_id", this.owner.getId().toString())
                .param("name", "beta_")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Beta_one"));
    }

    @Test
    @DisplayName("Should filter by validation and expose counts outside pending review")
    void shouldFilterByValidationAndExposeCounts() throws Exception {
        final DeckEntity clean = deck("Clean draft", this.owner, "draft", true);
        final DeckEntity broken = deck("Broken draft", this.owner, "draft", true);
        addCards(broken, 5, 0, 0);
        this.entityManager.flush();
        this.entityManager.clear();

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("has_issues", "true")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks[*].deck_name", hasItem("Broken draft")))
            .andExpect(jsonPath("$.decks[*].deck_name", not(hasItem("Clean draft"))));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("has_issues", "false")
                .param("include_validation", "true")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Clean draft"))
            .andExpect(jsonPath("$.decks[0].validation_status").value("legal"))
            .andExpect(jsonPath("$.decks[0].error_count").value(0))
            .andExpect(jsonPath("$.decks[0].warning_count").value(0));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "Broken")
                .param("include_validation", "true")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Broken draft"))
            .andExpect(jsonPath("$.decks[0].validation_status").value("illegal"))
            .andExpect(jsonPath("$.decks[0].error_count").value(1))
            .andExpect(jsonPath("$.decks[0].warning_count").value(1));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("validation_status", "legal")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.decks[0].deck_name").value("Clean draft"))
            .andExpect(jsonPath("$.decks[0].validation_status").value("legal"));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("validation_status", "illegal")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks[*].deck_name", hasItem("Broken draft")))
            .andExpect(jsonPath("$.decks[*].deck_name", not(hasItem("Clean draft"))));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("has_issues", "true")
                .param("validation_status", "legal")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(0));

        this.mockMvc.perform(get("/decks")
                .param("user_id", this.owner.getId().toString())
                .param("has_issues", "true")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.decks[*].deck_name", hasItem("Broken draft")))
            .andExpect(jsonPath("$.decks[*].deck_name", not(hasItem("Clean draft"))));

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("validation_status", "maybe")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("INVALID_DECK_COMPOSITION"));
    }

    @Test
    @DisplayName("Should allow 1000 visible decks with validation filter and reject 1001")
    void shouldEnforceValidationFilterLimitBoundary() throws Exception {
        final List<DeckEntity> limitDecks = java.util.stream.IntStream.rangeClosed(1, 1_000)
            .mapToObj(index -> {
                final DeckEntity deck = new DeckEntity();
                deck.setName(String.format("Limit deck %04d", index));
                deck.setUserId(this.owner.getId());
                deck.setFormatId(this.format.getId());
                deck.setStatus("draft");
                deck.setIsPrivate(true);
                return deck;
            })
            .toList();
        this.deckRepository.saveAllAndFlush(limitDecks);
        this.entityManager.clear();

        this.mockMvc.perform(get("/decks/summaries")
                .param("user_id", this.owner.getId().toString())
                .param("name", "Limit deck")
                .param("has_issues", "false")
                .param("pagesize", "20")
                .param("pagenumber", "49")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1_000))
            .andExpect(jsonPath("$.decks", hasSize(20)))
            .andExpect(jsonPath("$.page_info.current_page").value(49))
            .andExpect(jsonPath("$.page_info.total_pages").value(50));

        deck("Limit deck 1001", this.owner, "draft", true);
        this.entityManager.flush();
        this.entityManager.clear();

        this.mockMvc.perform(get("/decks")
                .param("user_id", this.owner.getId().toString())
                .param("name", "Limit deck")
                .param("validation_status", "legal")
                .header("Authorization", bearer(this.owner)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.path").value("/decks"))
            .andExpect(jsonPath("$.message").isNotEmpty())
            .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    private String bearer(UserEntity user) {
        return "Bearer " + this.jwtService.issueAccessToken(User.builder()
            .id(user.getId())
            .username(user.getUsername())
            .role(user.getRole())
            .build());
    }

    private UserEntity saveUser(String username, String email) {
        final UserEntity user = new UserEntity();
        user.setName(username);
        user.setUsername(username);
        user.setEmail(email);
        user.setCountry("USA");
        user.setHashedPassword("hashed-password");
        user.setRole("USER");
        user.setIsActive(true);
        user.setEmailVerifiedAt(LocalDateTime.now());
        user.setCreatedAt(LocalDateTime.now());
        return this.userRepository.save(user);
    }

    private DeckEntity deck(String name, UserEntity user, String status, boolean isPrivate) {
        final DeckEntity deck = new DeckEntity();
        deck.setName(name);
        deck.setUserId(user.getId());
        deck.setFormatId(this.format.getId());
        deck.setStatus(status);
        deck.setIsPrivate(isPrivate);
        deck.setCoverCardId(this.cover.getId());
        return this.deckRepository.save(deck);
    }

    private void addCards(DeckEntity deck, int main, int sideboard, int maybeboard) {
        final java.util.List<CardInDeckEntity> rows = new java.util.ArrayList<>();
        if (main > 0) {
            rows.add(entry(deck, main, "main"));
        }
        if (sideboard > 0) {
            rows.add(entry(deck, sideboard, "sideboard"));
        }
        if (maybeboard > 0) {
            rows.add(entry(deck, maybeboard, "maybeboard"));
        }
        this.cardInDeckRepository.saveAllAndFlush(rows);
    }

    private CardInDeckEntity entry(DeckEntity deck, int quantity, String section) {
        return CardInDeckEntity.builder()
            .deckId(deck.getId())
            .cardId(this.cover.getId())
            .quantity(quantity)
            .section(section)
            .build();
    }

    private CardEntity card(String name, String artCropUrl) {
        final CardEntity card = new CardEntity();
        card.setName(name);
        card.setOracleId(UUID.randomUUID());
        card.setScryfallId(UUID.randomUUID());
        card.setRarity("rare");
        card.setCmc(1);
        card.setCardType("Instant");
        card.setTypeLine("Instant");
        card.setCardText("");
        card.setImageUrl("https://example.test/card.jpg");
        card.setArtCropUrl(artCropUrl);
        card.setLanguage("en");
        card.setFoil(false);
        card.setPromo(false);
        card.setGameChanger(false);
        return card;
    }
}
