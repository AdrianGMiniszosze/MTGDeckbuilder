package com.deckbuilder.mtgdeckbuilder.integration;

import com.deckbuilder.mtgdeckbuilder.application.importing.ImportCard;
import com.deckbuilder.mtgdeckbuilder.application.importing.ScryfallCardMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardLegalityRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.CardRulingRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.importer.ScryfallBulkReader;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardRulingEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardColor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Card catalogue HTTP integration tests")
@Transactional
@AutoConfigureMockMvc
class CardCatalogHttpIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CardLegalityRepository cardLegalityRepository;

    @Autowired
    private CardRulingRepository cardRulingRepository;

    @Autowired
    private SetRepository setRepository;

    @Autowired
    private FormatRepository formatRepository;

    @Autowired
    private ScryfallBulkReader scryfallBulkReader;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    private SetEntity set;
    private SetEntity reprintSet;
    private FormatEntity format;
    private CardEntity bolt;
    private CardEntity reprint;
    private CardEntity serra;
    private CardEntity obsolete;

    @BeforeEach
    void setUp() {
        this.set = saveSet("Catalog Set", "CST", LocalDate.of(2024, 1, 1));
        this.reprintSet = saveSet("Catalog Reprint", "CRP", LocalDate.of(2020, 6, 1));
        this.format = this.formatRepository.save(FormatEntity.builder()
            .name("Catalog Format").description("Fixture").minDeckSize(0).maxCopies(4).build());

        final UUID boltOracle = UUID.randomUUID();
        this.bolt = this.cardRepository.save(card("Lightning Bolt", boltOracle, this.set, "common", 1,
            "Instant", null, null, "R", false));
        this.reprint = this.cardRepository.save(card("Lightning Bolt", boltOracle, this.reprintSet, "common", 1,
            "Instant", null, null, "R", false));
        this.reprint.setCollectorNumber("42");
        this.cardRepository.saveAndFlush(this.reprint);
        this.serra = this.cardRepository.save(card("Serra Angel", UUID.randomUUID(), this.set, "rare", 5,
            "Creature", "4", "4", "W", false));
        this.serra.setKeywords(new java.util.ArrayList<>(List.of("Flying")));
        this.cardRepository.saveAndFlush(this.serra);
        this.obsolete = this.cardRepository.save(card("Obsolete Bolt", UUID.randomUUID(), this.set, "common", 2,
            "Instant", null, null, "R", true));

        this.cardLegalityRepository.saveAndFlush(legality(this.bolt.getId(), "legal"));
        this.cardLegalityRepository.saveAndFlush(legality(this.serra.getId(), "legal"));
        this.cardLegalityRepository.saveAndFlush(legality(this.obsolete.getId(), "banned"));

        this.cardRulingRepository.saveAndFlush(new CardRulingEntity(boltOracle, LocalDate.of(2024, 2, 1),
            "Bolt deals damage.", "wotc"));
        this.entityManager.clear();
    }

    @Test
    @DisplayName("Should return one card with its set metadata and a 404 for unknown ids")
    void shouldGetCardDetail() throws Exception {
        this.mockMvc.perform(get("/cards/{id}", this.bolt.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(this.bolt.getId().intValue()))
            .andExpect(jsonPath("$.card_name").value("Lightning Bolt"))
            .andExpect(jsonPath("$.mana_cost").value("{R}"))
            .andExpect(jsonPath("$.set_code").value("CST"))
            .andExpect(jsonPath("$.set_name").value("Catalog Set"));

        this.mockMvc.perform(get("/cards/{id}", 999_999))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("CARD_NOT_FOUND"));
    }

    @Test
    @DisplayName("Should return legalities and rulings for the card detail")
    void shouldGetLegalitiesAndRulings() throws Exception {
        this.mockMvc.perform(get("/cards/{id}/legalities", this.bolt.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].format_name").value("Catalog Format"))
            .andExpect(jsonPath("$[0].status").value("legal"));

        this.mockMvc.perform(get("/cards/{id}/rulings", this.bolt.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].source").value("wotc"))
            .andExpect(jsonPath("$[0].comment").value("Bolt deals damage."));
    }

    @Test
    @DisplayName("Should paginate printings and filter them by set")
    void shouldPaginateAndFilterPrintings() throws Exception {
        this.mockMvc.perform(get("/cards").param("pagesize", "100")
                .param("pagenumber", String.valueOf(Integer.MAX_VALUE)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cards", hasSize(0)))
            .andExpect(jsonPath("$.page_info.current_page").value(10_000));

        final String hugePage = String.valueOf(Integer.MAX_VALUE);
        this.mockMvc.perform(get("/cards/search").param("pagesize", "100").param("pagenumber", hugePage))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cards", hasSize(0)))
            .andExpect(jsonPath("$.page_info.current_page").value(10_000));
        this.mockMvc.perform(get("/cards/search").param("pagesize", "100").param("pagenumber", hugePage)
                .param("unique", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cards", hasSize(0)))
            .andExpect(jsonPath("$.page_info.current_page").value(10_000));

        this.mockMvc.perform(get("/cards/{id}/printings", this.bolt.getId())
                .param("pagesize", "1").param("pagenumber", "0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2))
            .andExpect(jsonPath("$.items", hasSize(1)))
            .andExpect(jsonPath("$.page_info.total_pages").value(2));

        this.mockMvc.perform(get("/cards/{id}/printings", this.bolt.getId()).param("q", "CRP"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.items[0].set_code").value("CRP"))
            .andExpect(jsonPath("$.items[0].collector_number").value("42"));

        this.mockMvc.perform(get("/cards/{id}/printings", this.bolt.getId())
                .param("pagesize", "100")
                .param("pagenumber", String.valueOf(Integer.MAX_VALUE)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(0)))
            .andExpect(jsonPath("$.page_info.current_page").value(10_000));
    }

    @Test
    @DisplayName("Should return random cards and reject a count outside the contract")
    void shouldReturnRandomCards() throws Exception {
        this.mockMvc.perform(get("/cards/random").param("count", "1").param("rarity", "rare"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].card_name").value("Serra Angel"));

        this.mockMvc.perform(get("/cards/random").param("count", "0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"));
    }

    @Test
    @DisplayName("Should bind the search filters by their OpenAPI names")
    void shouldBindSearchFilters() throws Exception {
        this.mockMvc.perform(get("/cards/search")
                .param("cmc_min", "2")
                .param("power_min", "4")
                .param("set_id", this.set.getId().toString())
                .param("format_id", this.format.getId().toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Serra Angel"));

        this.mockMvc.perform(get("/cards/search").param("keywords", "flying"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Serra Angel"));

        this.mockMvc.perform(get("/cards/search").param("keywords", "flying,trample"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(0));
    }

    @Test
    @DisplayName("Should search and return compact identity for a fixture-imported multicolor card")
    void shouldSearchFixtureImportedMulticolorCardAndHonorApiContract() throws Exception {
        importFixtureCards("importer/default-cards-sample.jsonl");

        this.mockMvc.perform(get("/cards/search")
                .param("name", "Krav, the Unredeemed").param("colors", "BR"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2))
            .andExpect(jsonPath("$.cards[0].color_identity").value("BR"))
            .andExpect(jsonPath("$.cards[0].color_identity", matchesPattern("^[WUBRG]*$")));

        this.mockMvc.perform(get("/cards/search")
                .param("name", "Krav, the Unredeemed").param("colors", "BR")
                .param("colors_match", "within"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2));

        this.mockMvc.perform(get("/cards/search")
                .param("name", "Krav, the Unredeemed").param("colors", "B")
                .param("colors_match", "within"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(0));

        this.mockMvc.perform(get("/cards/search")
                .param("name", "Krav, the Unredeemed").param("colors", "BR")
                .param("unique", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].color_identity").value("BR"));
    }

    @Test
    @DisplayName("Should search card text by comma-separated AND terms")
    void shouldSearchTextTerms() throws Exception {
        saveTextCard("Text Both", "Target player draws a card, then discards a card.");
        saveTextCard("Text Draw", "Draw a card.");
        saveTextCard("Text Discard", "Target player discards a card.");
        saveTextCard("Text Percent", "100% pure.");
        saveTextCard("Text Underscore", "under_score.");

        this.mockMvc.perform(get("/cards/search")
                .param("text_contains", "target player, draw, discard"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Text Both"));

        this.mockMvc.perform(get("/cards/search")
                .param("text_contains", "discard, draw, target player"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Text Both"));

        this.mockMvc.perform(get("/cards/search").param("text_contains", "draw a card"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Text Draw"));

        this.mockMvc.perform(get("/cards/search").param("text_contains", "draw,,discard,"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Text Both"));

        this.mockMvc.perform(get("/cards/search").param("text_contains", "%"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Text Percent"));

        this.mockMvc.perform(get("/cards/search").param("text_contains", "_"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Text Underscore"));

        this.mockMvc.perform(get("/cards/search").param("text_contains", "   "))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(8));

        this.mockMvc.perform(get("/cards/search")
                .param("text_contains", "a,b,c,d,e,f,g,h,i,j,k"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"));
    }

    @Test
    @DisplayName("Should deduplicate unique printings when searching text")
    void shouldDeduplicateUniqueTextSearch() throws Exception {
        this.bolt.setCardText("UniqueBoltText.");
        this.reprint.setCardText("UniqueBoltText.");
        this.cardRepository.saveAllAndFlush(List.of(this.bolt, this.reprint));

        this.mockMvc.perform(get("/cards/search")
                .param("text_contains", "uniquebolttext")
                .param("unique", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards.length()").value(1));
    }

    @Test
    @DisplayName("Should match color identities within the requested set")
    void shouldMatchColorsWithin() throws Exception {
        this.cardRepository.saveAndFlush(card("Absorb", UUID.randomUUID(), this.set, "rare", 3,
            "Instant", null, null, "WU", false));
        this.cardRepository.saveAndFlush(card("Ornithopter", UUID.randomUUID(), this.set, "uncommon", 0,
            "Artifact", "0", "2", "", false));
        this.cardRepository.saveAndFlush(card("Counterspell", UUID.randomUUID(), this.set, "common", 2,
            "Instant", null, null, "U", false));

        this.mockMvc.perform(get("/cards/search")
                .param("colors", "WU").param("colors_match", "within"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(4))
            .andExpect(jsonPath("$.cards[*].card_name",
                hasItems("Absorb", "Counterspell", "Ornithopter", "Serra Angel")));

        this.mockMvc.perform(get("/cards/search")
                .param("colors", "W").param("colors_match", "within"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(2))
            .andExpect(jsonPath("$.cards[*].card_name", hasItems("Ornithopter", "Serra Angel")));

        this.mockMvc.perform(get("/cards/search")
                .param("colors", "R").param("colors_match", "within")
                .param("include_obsolete", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(4))
            .andExpect(jsonPath("$.cards[*].card_name",
                hasItems("Obsolete Bolt", "Ornithopter")));
    }

    @Test
    @DisplayName("Should keep exact color matching as the default and explicit mode")
    void shouldKeepExactColorMatch() throws Exception {
        this.cardRepository.saveAndFlush(card("Absorb", UUID.randomUUID(), this.set, "rare", 3,
            "Instant", null, null, "WU", false));

        this.mockMvc.perform(get("/cards/search").param("colors", "WU"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Absorb"));

        this.mockMvc.perform(get("/cards/search")
                .param("colors", "WU").param("colors_match", "exact"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Absorb"));

        this.mockMvc.perform(get("/cards/search").param("colors", "W"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Serra Angel"));
    }

    @Test
    @DisplayName("Should clamp page size and negative page numbers over HTTP")
    void shouldClampPaginationOverHttp() throws Exception {
        this.mockMvc.perform(get("/cards/search")
                .param("pagesize", "0")
                .param("pagenumber", "-3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page_info.page_size").value(1))
            .andExpect(jsonPath("$.page_info.current_page").value(0));

        this.mockMvc.perform(get("/cards/search")
                .param("pagesize", "1000")
                .param("pagenumber", "0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page_info.page_size").value(100));
    }

    @Test
    @DisplayName("Should map every legality status and printing rarity")
    void shouldMapLegalityStatusesAndPrintingRarities() throws Exception {
        for (final String status : List.of("restricted", "not_legal", "banned")) {
            final FormatEntity extra = this.formatRepository.save(FormatEntity.builder()
                .name("Catalog " + status).description("Fixture").minDeckSize(0).maxCopies(4).build());
            final CardLegalityEntity row = new CardLegalityEntity();
            row.setCardId(this.bolt.getId());
            row.setFormatId(extra.getId());
            row.setLegalityStatus(status);
            this.cardLegalityRepository.saveAndFlush(row);
        }
        this.entityManager.flush();
        this.entityManager.clear();
        this.mockMvc.perform(get("/cards/{id}/legalities", this.bolt.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].status", hasItems("legal", "restricted", "not_legal", "banned")));

        final UUID oracle = UUID.randomUUID();
        final CardEntity base = this.cardRepository.save(card("Rarity Base", oracle, this.set, "common", 1,
            "Instant", null, null, "R", false));
        int collector = 10;
        for (final String rarity : List.of("uncommon", "rare", "mythic", "bonus", "special")) {
            final CardEntity printing = card("Rarity Base", oracle, this.set, rarity, 1,
                "Instant", null, null, "R", false);
            printing.setCollectorNumber(String.valueOf(collector++));
            this.cardRepository.save(printing);
        }
        this.cardRepository.flush();
        this.mockMvc.perform(get("/cards/{id}/printings", base.getId()).param("pagesize", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(6))
            .andExpect(jsonPath("$.items[*].rarity",
                hasItems("common", "uncommon", "rare", "mythic", "bonus", "special")));
    }

    @Test
    @DisplayName("Should bind commander_only and keep commander-eligible cards")
    void shouldBindCommanderOnly() throws Exception {
        final CardEntity legend = card("Catalog Legend", UUID.randomUUID(), this.set, "rare", 3,
            "Creature", "3", "3", "W", false);
        legend.setTypeLine("Legendary Creature — Human");
        legend.setCardSupertype("Legendary");
        this.cardRepository.saveAndFlush(legend);

        this.mockMvc.perform(get("/cards/search").param("commander_only", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Catalog Legend"));
    }

    @Test
    @DisplayName("Should reject an unknown colors_match value")
    void shouldRejectUnknownColorsMatch() throws Exception {
        this.mockMvc.perform(get("/cards/search")
                .param("colors", "WU").param("colors_match", "subset"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("INVALID_PARAMETER"));
    }

    @Test
    @DisplayName("Should count unique representatives that match within")
    void shouldCountUniqueWithinMatches() throws Exception {
        this.mockMvc.perform(get("/cards/search")
                .param("colors", "R").param("colors_match", "within")
                .param("unique", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards.length()").value(1));
    }

    @Test
    @DisplayName("Should hide obsolete cards unless they are requested")
    void shouldHideObsoleteCards() throws Exception {
        this.mockMvc.perform(get("/cards/search").param("name", "Obsolete"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(0));

        this.mockMvc.perform(get("/cards/search").param("name", "Obsolete").param("include_obsolete", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total_count").value(1))
            .andExpect(jsonPath("$.cards[0].card_name").value("Obsolete Bolt"));
    }

    @Test
    @DisplayName("Should sort by power and keep non-numeric stats last")
    void shouldSortByNumericStat() throws Exception {
        this.mockMvc.perform(get("/cards/search").param("sort_by", "power").param("sort_order", "desc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.cards[0].card_name").value("Serra Angel"));
    }

    private SetEntity saveSet(String name, String code, LocalDate releasedAt) {
        final SetEntity entity = new SetEntity();
        entity.setName(name);
        entity.setCode(code);
        entity.setReleasedAt(releasedAt);
        return this.setRepository.save(entity);
    }

    private CardEntity saveTextCard(String name, String text) {
        final CardEntity card = card(name, UUID.randomUUID(), this.set, "common", 1,
            "Instant", null, null, "R", false);
        card.setCardText(text);
        return this.cardRepository.saveAndFlush(card);
    }

    private void importFixtureCards(String resource) throws Exception {
        final Path fixture = Path.of(Objects.requireNonNull(
            getClass().getClassLoader().getResource(resource)).toURI());
        try (Stream<JsonNode> stream = this.scryfallBulkReader.read(fixture)) {
            stream.map(ScryfallCardMapper::toImportCard)
                .flatMap(Optional::stream)
                .filter(card -> card.name().equals("Krav, the Unredeemed"))
                .forEach(this::persistFixtureCard);
        }
    }

    private CardEntity persistFixtureCard(ImportCard imported) {
        final CardEntity card = card(imported.name(), imported.oracleId(), this.set, imported.rarity(),
            imported.cmc(), imported.cardType(), imported.power(), imported.toughness(),
            imported.colorIdentity(), false);
        card.setScryfallId(imported.scryfallId());
        card.setManaCost(imported.manaCost());
        card.setCardText(imported.cardText());
        card.setTypeLine(imported.typeLine());
        card.setCardSupertype(imported.cardSupertype());
        card.setImageUrl(imported.imageUrl());
        return this.cardRepository.saveAndFlush(card);
    }

    private CardEntity card(String name, UUID oracleId, SetEntity cardSet, String rarity, int cmc, String cardType,
            String power, String toughness, String colorIdentity, boolean obsolete) {
        final CardEntity card = new CardEntity();
        card.setName(name);
        card.setOracleId(oracleId);
        card.setScryfallId(UUID.randomUUID());
        card.setCardSetId(cardSet.getId());
        card.setRarity(rarity);
        card.setCmc(cmc);
        card.setCardType(cardType);
        card.setTypeLine(cardType);
        card.setManaCost("{R}");
        card.setCardText("");
        card.setImageUrl("https://example.test/" + name.replace(' ', '-') + ".jpg");
        card.setLanguage("en");
        card.setCollectorNumber("1");
        card.setPower(power);
        card.setToughness(toughness);
        final String normalized = colorIdentity == null ? null : colorIdentity.toUpperCase(Locale.ROOT)
                .chars()
                .filter(ch -> "WUBRG".indexOf(ch) >= 0)
                .distinct()
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
        card.setColorIdentity(normalized);
        card.setColorIdentityColors(normalized == null ? new ArrayList<>() : normalized.chars()
                .mapToObj(ch -> CardColor.valueOf(String.valueOf((char) ch)))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new)));
        card.setFoil(false);
        card.setPromo(false);
        card.setGameChanger(false);
        card.setIsObsolete(obsolete);
        return card;
    }

    private CardLegalityEntity legality(Long cardId, String status) {
        final CardLegalityEntity entity = new CardLegalityEntity();
        entity.setCardId(cardId);
        entity.setFormatId(this.format.getId());
        entity.setLegalityStatus(status);
        return entity;
    }
}
