package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardColor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises HTTP reads without a test-managed transaction, matching production
 * where Open Session in View is disabled.
 */
@DisplayName("Closed JPA session HTTP integration tests")
@AutoConfigureMockMvc
class OpenSessionInViewHttpIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private SetRepository setRepository;

    @Autowired
    private Environment environment;

    private Long setId;
    private Long cardId;

    @BeforeEach
    void setUp() {
        final SetEntity set = new SetEntity();
        set.setName("Session Set");
        set.setCode("SES");
        set.setReleasedAt(LocalDate.of(2024, 1, 1));
        this.setId = this.setRepository.saveAndFlush(set).getId();

        final CardEntity card = new CardEntity();
        card.setName("Session Probe");
        card.setOracleId(UUID.randomUUID());
        card.setScryfallId(UUID.randomUUID());
        card.setCardSetId(this.setId);
        card.setRarity("common");
        card.setCmc(1);
        card.setCardType("Creature");
        card.setTypeLine("Creature — Probe");
        card.setManaCost("{R}");
        card.setCardText("Haste");
        card.setImageUrl("https://example.test/session-probe.jpg");
        card.setLanguage("en");
        card.setCollectorNumber("1");
        card.setColorIdentity("R");
        card.setColorIdentityColors(new ArrayList<>(List.of(CardColor.R)));
        card.setColors(new ArrayList<>(List.of(CardColor.R)));
        card.setKeywords(new ArrayList<>(List.of("Haste")));
        card.setTypes(new ArrayList<>(List.of("Creature")));
        card.setFoil(false);
        card.setPromo(false);
        card.setGameChanger(false);
        card.setIsObsolete(false);
        this.cardId = this.cardRepository.saveAndFlush(card).getId();
    }

    @AfterEach
    void tearDown() {
        if (this.cardId != null) {
            this.cardRepository.deleteById(this.cardId);
            this.cardRepository.flush();
        }
        if (this.setId != null) {
            this.setRepository.deleteById(this.setId);
            this.setRepository.flush();
        }
    }

    @Test
    @DisplayName("Should keep Open Session in View disabled")
    void shouldKeepOpenSessionInViewDisabled() {
        assertThat(this.environment.getProperty("spring.jpa.open-in-view", Boolean.class)).isFalse();
    }

    @Test
    @DisplayName("Should serve card search and detail without a request-scoped session")
    void shouldServeCardReadsWithoutOpenSessionInView() throws Exception {
        this.mockMvc.perform(get("/cards/search").param("name", "Session Probe"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Session Probe"))
            .andExpect(jsonPath("$.cards[0].color_identity").value("R"))
            .andExpect(jsonPath("$.cards[0].set_code").value("SES"));

        this.mockMvc.perform(get("/cards/{id}", this.cardId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.card_name").value("Session Probe"))
            .andExpect(jsonPath("$.set_code").value("SES"));
    }
}
