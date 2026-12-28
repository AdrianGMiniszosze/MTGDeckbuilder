package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardFaceEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardLegalityEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardRulingEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardColor;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.ColorMatchMode;
import tools.jackson.databind.node.JsonNodeFactory;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Exercises the dynamic Criteria API search and the native random query against a
 * real PostgreSQL instance, which is the only way to check generated SQL.
 */
@DisplayName("Card Repository Search Integration Tests")
class CardRepositorySearchIntegrationTest extends PostgresDataJpaTest {

    @Autowired
    private CardRepository cardRepository;

    @Autowired
    private CardLegalityRepository cardLegalityRepository;

    @Autowired
    private FormatRepository formatRepository;

    @Autowired
    private SetRepository setRepository;

    @Autowired
    private CardFaceRepository cardFaceRepository;

    @Autowired
    private CardRulingRepository cardRulingRepository;

    @Autowired
    private EntityManager entityManager;

    private CardEntity lightningBolt;
    private CardEntity counterspell;
    private FormatEntity modern;

    @BeforeEach
    void setUp() {
        lightningBolt = cardRepository.save(card("Lightning Bolt", "Instant", "common", 1, "R",
                "Deals 3 damage to any target.", null, null, 1L, false, false, "en"));
        cardRepository.save(card("Mountain", "Land", "common", 0, "R",
                "", null, null, 1L, false, false, "en"));
        CardEntity serraAngel = card("Serra Angel", "Creature", "uncommon", 5, "W",
                "Flying, vigilance.", "4", "4", 1L, false, true, "es");
        cardRepository.save(serraAngel);
        cardRepository.save(card("Llanowar Elves", "Creature", "common", 1, "G",
                "Add one green mana.", "1", "1", 2L, true, false, "en"));
        counterspell = card("Counterspell", "Instant", "rare", 2, "U",
                "Counter target spell.", null, null, 2L, false, false, "en");
        cardRepository.save(counterspell);
        cardRepository.flush();

        modern = formatRepository.save(FormatEntity.builder().name("Modern Search").description("test").build());
        formatRepository.flush();

        CardLegalityEntity legality = new CardLegalityEntity();
        legality.setCardId(lightningBolt.getId());
        legality.setFormatId(modern.getId());
        legality.setLegalityStatus("legal");
        cardLegalityRepository.save(legality);
        cardLegalityRepository.flush();
    }

    @Test
    @DisplayName("Should reject Criteria offsets that cannot fit JPA's integer offset")
    void shouldRejectCriteriaOffsetOverflow() {
        assertThatThrownBy(() -> cardRepository.searchCardsWithDetailedCriteria(
                CardSearchCriteria.builder().build(), PageRequest.of(21_474_837, 100)))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    @DisplayName("Should page printings in SQL and escape literal substring filters")
    void shouldPageAndFilterPrintingsInSql() {
        final UUID oracleId = lightningBolt.getOracleId();
        lightningBolt.setCardSetId(null);
        cardRepository.saveAndFlush(lightningBolt);
        final SetEntity specialSet = set("Test%Set", "T%S", LocalDate.of(2025, 1, 1));
        final CardEntity matching = reprint("Printing With Literal", oracleId, false);
        matching.setCardSetId(specialSet.getId());
        matching.setCollectorNumber("A_100");
        final CardEntity other = reprint("Other Printing", oracleId, false);
        other.setCollectorNumber("B200");
        cardRepository.saveAllAndFlush(List.of(matching, other));

        final Page<CardEntity> first = cardRepository.findPrintingsByOracleId(oracleId, lightningBolt.getId(), "%",
                PageRequest.of(0, 1));
        final Page<CardEntity> second = cardRepository.findPrintingsByOracleId(oracleId, lightningBolt.getId(), "%",
                PageRequest.of(1, 1));
        final Page<CardEntity> literal = cardRepository.findPrintingsByOracleId(oracleId, lightningBolt.getId(),
                "%\\%%", PageRequest.of(0, 10));

        assertThat(first.getContent()).hasSize(1);
        assertThat(second.getContent()).hasSize(1);
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(second.getTotalElements()).isEqualTo(3);
        assertThat(literal.getContent()).extracting(CardEntity::getId).containsExactly(matching.getId());
    }

    private CardEntity card(String name, String type, String rarity, int cmc, String colorIdentity, String text,
            String power, String toughness, Long setId, boolean foil, boolean promo, String language) {
        CardEntity card = new CardEntity();
        card.setName(name);
        card.setCardType(type);
        card.setTypeLine(type);
        card.setRarity(rarity);
        card.setCmc(cmc);
        final String normalized = colorIdentity == null ? null : colorIdentity.toUpperCase(Locale.ROOT)
                .chars()
                .filter(ch -> "WUBRG".indexOf(ch) >= 0)
                .distinct()
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
        card.setColorIdentity(normalized);
        card.setColorIdentityColors(normalized == null ? List.of() : normalized.chars()
                .mapToObj(ch -> CardColor.valueOf(String.valueOf((char) ch)))
                .toList());
        card.setCardText(text);
        card.setPower(power);
        card.setToughness(toughness);
        card.setCardSetId(setId);
        card.setFoil(foil);
        card.setPromo(promo);
        card.setLanguage(language);
        card.setImageUrl("http://example.com/" + name.replace(' ', '-') + ".jpg");
        card.setScryfallId(UUID.randomUUID());
        card.setOracleId(UUID.randomUUID());
        return card;
    }

    private Page<CardEntity> search(CardSearchCriteria criteria) {
        return cardRepository.searchCardsWithDetailedCriteria(criteria, PageRequest.of(0, 10));
    }

    private List<String> names(Page<CardEntity> page) {
        return page.getContent().stream().map(CardEntity::getName).toList();
    }

    private SetEntity set(String name, String code, LocalDate releasedAt) {
        final SetEntity set = new SetEntity();
        set.setName(name);
        set.setCode(code);
        set.setReleasedAt(releasedAt);
        return setRepository.save(set);
    }

    private Page<CardEntity> uniqueSearch(CardSearchCriteria criteria) {
        return cardRepository.searchUniqueCardsWithDetailedCriteria(criteria, PageRequest.of(0, 10));
    }

    @Nested
    @DisplayName("Commander-only search")
    class CommanderOnlySearchTests {

        @Test
        @DisplayName("Should keep legendary creatures, commander text and Backgrounds")
        void shouldFilterCommanderEligibleCards() {
            // Given
            final CardEntity legendary = cardRepository.save(card("Commander Legend", "Legendary Creature — Goblin",
                    "rare", 3, "R", "Haste.", "3", "3", 1L, false, false, "en"));
            final CardEntity walker = cardRepository.save(card("Commander Walker", "Legendary Planeswalker — Teferi",
                    "mythic", 4, "U", "Teferi can be your commander.", null, null, 1L, false, false, "en"));
            final CardEntity background = cardRepository.save(card("Commander Background",
                    "Legendary Enchantment — Background", "uncommon", 2, "W",
                    "Commander creatures you own have partner.", null, null, 1L, false, false, "en"));
            final CardEntity ordinary = cardRepository.save(card("Ordinary Creature", "Creature — Elf",
                    "common", 1, "G", "Add one green mana.", "1", "1", 1L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().commanderOnly(true).build());

            // Then
            assertThat(names(result)).contains(legendary.getName(), walker.getName(), background.getName())
                .doesNotContain(ordinary.getName(), "Lightning Bolt", "Mountain", "Serra Angel");
        }

        @Test
        @DisplayName("Should apply commander_only before the unique dedupe")
        void shouldFilterBeforeUniqueDedupe() {
            // Given
            final CardEntity legendary = cardRepository.save(card("Unique Commander Legend",
                    "Legendary Creature — Goblin", "rare", 3, "R", "Haste.", "3", "3", 1L, false, false, "en"));
            final CardEntity ordinary = cardRepository.save(card("Unique Ordinary Creature", "Creature — Elf",
                    "common", 1, "G", "Add one green mana.", "1", "1", 1L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = uniqueSearch(CardSearchCriteria.builder()
                .commanderOnly(true).unique(true).build());

            // Then
            assertThat(names(result)).contains(legendary.getName()).doesNotContain(ordinary.getName());
        }
    }

    @Nested
    @DisplayName("Unique search")
    class UniqueSearchTests {

        @Test
        @DisplayName("Should return the newest printing per oracle_id and keep ties deterministic")
        void shouldReturnNewestRepresentative() {
            // Given
            final UUID oracle = UUID.randomUUID();
            final SetEntity oldSet = set("Unique Old Set", "uos", LocalDate.of(2020, 1, 1));
            final SetEntity newSet = set("Unique New Set", "uns", LocalDate.of(2024, 1, 1));
            final CardEntity oldPrinting = printing("Unique Card", oracle, oldSet, "common", 1, "R", false);
            final CardEntity newPrinting = printing("Unique Card", oracle, newSet, "common", 1, "R", false);
            final CardEntity sameDateHigherId = printing("Unique Card", oracle, newSet, "common", 1, "R", false);
            cardRepository.saveAllAndFlush(List.of(oldPrinting, newPrinting, sameDateHigherId));

            // When
            final Page<CardEntity> unique = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Card").unique(true).build());
            final Page<CardEntity> all = search(CardSearchCriteria.builder().name("Unique Card").build());

            // Then
            assertThat(unique.getContent()).extracting(CardEntity::getId)
                .containsExactly(sameDateHigherId.getId());
            assertThat(unique.getTotalElements()).isEqualTo(1);
            assertThat(all.getTotalElements()).isEqualTo(3);
        }

        @Test
        @DisplayName("Should paginate unique results without repeats or gaps")
        void shouldPaginateUniqueResults() {
            // Given
            final SetEntity set = set("Unique Page Set", "ups", LocalDate.of(2024, 1, 1));
            for (String name : List.of("Paged One", "Paged Two", "Paged Three")) {
                final UUID oracle = UUID.randomUUID();
                cardRepository.save(printing(name, oracle, set, "common", 1, "R", false));
                cardRepository.save(printing(name, oracle, set, "common", 2, "U", false));
            }
            cardRepository.flush();

            // When
            final Page<CardEntity> first = cardRepository.searchUniqueCardsWithDetailedCriteria(
                CardSearchCriteria.builder().name("Paged").unique(true).build(), PageRequest.of(0, 2));
            final Page<CardEntity> second = cardRepository.searchUniqueCardsWithDetailedCriteria(
                CardSearchCriteria.builder().name("Paged").unique(true).build(), PageRequest.of(1, 2));

            // Then
            assertThat(first.getTotalElements()).isEqualTo(3);
            assertThat(second.getTotalElements()).isEqualTo(3);
            assertThat(first.getContent()).hasSize(2);
            assertThat(second.getContent()).hasSize(1);
            assertThat(first.getContent()).extracting(CardEntity::getOracleId)
                .doesNotContainAnyElementsOf(second.getContent().stream()
                    .map(CardEntity::getOracleId).toList());
        }

        @Test
        @DisplayName("Should return cards without oracle_id individually")
        void shouldReturnNullOracleCardsIndividually() {
            // Given
            final CardEntity first = printing("Null Oracle One", null, null, "common", 1, "R", false);
            final CardEntity second = printing("Null Oracle Two", null, null, "common", 2, "U", false);
            cardRepository.saveAllAndFlush(List.of(first, second));

            // When
            final Page<CardEntity> result = uniqueSearch(CardSearchCriteria.builder()
                .name("Null Oracle").unique(true).build());

            // Then
            assertThat(result.getTotalElements()).isEqualTo(2);
            assertThat(result.getContent()).extracting(CardEntity::getId)
                .containsExactlyInAnyOrder(first.getId(), second.getId());
        }

        @Test
        @DisplayName("Should apply set, rarity, color and obsolete filters before dedupe")
        void shouldApplyFiltersBeforeDedupe() {
            // Given
            final UUID oracle = UUID.randomUUID();
            final SetEntity visibleSet = set("Unique Filter Visible", "ufv", LocalDate.of(2020, 1, 1));
            final SetEntity obsoleteSet = set("Unique Filter Obsolete", "ufo", LocalDate.of(2024, 1, 1));
            final CardEntity visible = printing("Unique Filter", oracle, visibleSet, "common", 1, "R", false);
            final CardEntity obsolete = printing("Unique Filter", oracle, obsoleteSet, "rare", 5, "U", true);
            cardRepository.saveAllAndFlush(List.of(visible, obsolete));

            final FormatEntity uniqueFormat = formatRepository.save(FormatEntity.builder()
                .name("Unique Filter Format").description("test").build());
            final CardLegalityEntity legality = new CardLegalityEntity();
            legality.setCardId(obsolete.getId());
            legality.setFormatId(uniqueFormat.getId());
            legality.setLegalityStatus("legal");
            cardLegalityRepository.saveAndFlush(legality);

            // When / Then
            final Page<CardEntity> withoutObsolete = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Filter").unique(true).build());
            final Page<CardEntity> withObsolete = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Filter").unique(true).includeObsolete(true).build());
            final Page<CardEntity> rare = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Filter").unique(true).includeObsolete(true).rarity("rare").build());
            final Page<CardEntity> color = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Filter").unique(true).includeObsolete(true).colors("U").build());
            final Page<CardEntity> format = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Filter").unique(true).includeObsolete(true).formatId(uniqueFormat.getId()).build());
            final Page<CardEntity> set = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique Filter").unique(true).setId(visibleSet.getId()).build());

            assertThat(withoutObsolete.getContent()).extracting(CardEntity::getId)
                .containsExactly(visible.getId());
            assertThat(withObsolete.getContent()).extracting(CardEntity::getId)
                .containsExactly(obsolete.getId());
            assertThat(rare.getContent()).extracting(CardEntity::getId)
                .containsExactly(obsolete.getId());
            assertThat(color.getContent()).extracting(CardEntity::getId)
                .containsExactly(obsolete.getId());
            assertThat(format.getContent()).extracting(CardEntity::getId)
                .containsExactly(obsolete.getId());
            assertThat(set.getContent()).extracting(CardEntity::getId)
                .containsExactly(visible.getId());
        }

        @Test
        @DisplayName("Should apply within before unique dedupe and count representatives")
        void shouldApplyWithinBeforeUniqueDedupe() {
            // Given - one oracle with WU/W printings and another with two U printings
            final UUID mixedOracle = UUID.randomUUID();
            final UUID blueOracle = UUID.randomUUID();
            cardRepository.saveAllAndFlush(List.of(
                printing("Unique Color", mixedOracle, null, "common", 1, "WU", false),
                printing("Unique Color", mixedOracle, null, "common", 2, "W", false),
                printing("Unique Blue", blueOracle, null, "common", 1, "U", false),
                printing("Unique Blue", blueOracle, null, "common", 2, "U", false)));

            // When
            final Page<CardEntity> withinWu = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique").colors("WU").colorsMatch(ColorMatchMode.WITHIN).unique(true).build());
            final Page<CardEntity> withinW = uniqueSearch(CardSearchCriteria.builder()
                .name("Unique").colors("W").colorsMatch(ColorMatchMode.WITHIN).unique(true).build());

            // Then - the filter runs before dedupe and total_count matches the page
            assertThat(withinWu.getTotalElements()).isEqualTo(2);
            assertThat(withinWu.getContent()).extracting(CardEntity::getOracleId)
                .containsExactlyInAnyOrder(mixedOracle, blueOracle);
            assertThat(withinW.getTotalElements()).isEqualTo(1);
            assertThat(withinW.getContent()).extracting(CardEntity::getOracleId)
                .containsExactly(mixedOracle);
        }

        @Test
        @DisplayName("Should apply comma text terms before unique dedupe on both routes")
        void shouldApplyCommaTextTermsBeforeUniqueDedupe() {
            // Given - one oracle has draw in one printing and discard in another;
            // only the second oracle has a single printing with both terms.
            final UUID splitOracle = UUID.randomUUID();
            final UUID bothOracle = UUID.randomUUID();

            final CardEntity draw = card("Unique Text Split", "Instant", "common", 1, "R",
                "draw a card", null, null, null, false, false, "en");
            draw.setOracleId(splitOracle);
            final CardEntity discard = card("Unique Text Split", "Instant", "common", 1, "R",
                "discard a card", null, null, null, false, false, "en");
            discard.setOracleId(splitOracle);
            final CardEntity both = card("Unique Text Both", "Instant", "common", 1, "R",
                "draw a card, then discard a card", null, null, null, false, false, "en");
            both.setOracleId(bothOracle);
            cardRepository.saveAllAndFlush(List.of(draw, discard, both));

            // When
            final Page<CardEntity> criteria = search(CardSearchCriteria.builder()
                .textContains("draw, discard").build());
            final Page<CardEntity> unique = uniqueSearch(CardSearchCriteria.builder()
                .textContains("draw, discard").unique(true).build());

            // Then - both routes exclude the split oracle and count one representative
            assertThat(criteria.getContent()).extracting(CardEntity::getId)
                .containsExactly(both.getId());
            assertThat(unique.getTotalElements()).isEqualTo(1);
            assertThat(unique.getContent()).extracting(CardEntity::getOracleId)
                .containsExactly(bothOracle);
        }

        @Test
        @DisplayName("Should apply the keyword filter and game rarity order to the native query")
        void shouldApplyKeywordsAndRarityOrder() {
            // Given
            final CardEntity common = printing("Rarity Order Common", UUID.randomUUID(), null, "common", 1, "R", false);
            common.setKeywords(List.of("Flash"));
            final CardEntity rare = printing("Rarity Order Rare", UUID.randomUUID(), null, "rare", 1, "R", false);
            final CardEntity mythic = printing("Rarity Order Mythic", UUID.randomUUID(), null, "mythic", 1, "R", false);
            cardRepository.saveAllAndFlush(List.of(common, rare, mythic));

            // When
            final List<CardEntity> keyword = uniqueSearch(CardSearchCriteria.builder()
                .name("Rarity Order").keywords("flash").unique(true).build()).getContent();
            final List<CardEntity> ascending = uniqueSearch(CardSearchCriteria.builder()
                .name("Rarity Order").unique(true).sortBy("rarity").sortOrder("asc").build()).getContent();
            final List<CardEntity> descending = uniqueSearch(CardSearchCriteria.builder()
                .name("Rarity Order").unique(true).sortBy("rarity").sortOrder("desc").build()).getContent();

            // Then
            assertThat(keyword).extracting(CardEntity::getId).containsExactly(common.getId());
            assertThat(ascending).extracting(CardEntity::getId)
                .containsExactly(common.getId(), rare.getId(), mythic.getId());
            assertThat(descending).extracting(CardEntity::getId)
                .containsExactly(mythic.getId(), rare.getId(), common.getId());
        }

        @Test
        @DisplayName("Should sort unique representatives deterministically")
        void shouldSortUniqueRepresentatives() {
            // Given
            final SetEntity set = set("Unique Sort Set", "uss", LocalDate.of(2024, 1, 1));
            final CardEntity high = printing("Sorted High", UUID.randomUUID(), set, "common", 5, "R", false);
            final CardEntity low = printing("Sorted Low", UUID.randomUUID(), set, "common", 1, "U", false);
            cardRepository.saveAllAndFlush(List.of(high, low));

            // When
            final Page<CardEntity> ascending = uniqueSearch(CardSearchCriteria.builder()
                .name("Sorted").unique(true).sortBy("cmc").sortOrder("asc").build());
            final Page<CardEntity> descending = uniqueSearch(CardSearchCriteria.builder()
                .name("Sorted").unique(true).sortBy("cmc").sortOrder("desc").build());

            // Then
            assertThat(ascending.getContent()).extracting(CardEntity::getId)
                .containsExactly(low.getId(), high.getId());
            assertThat(descending.getContent()).extracting(CardEntity::getId)
                .containsExactly(high.getId(), low.getId());
        }

        @Test
        @DisplayName("Should apply every unique filter and sort option")
        void shouldCoverUniqueFiltersAndSorts() {
            // Given
            final SetEntity set = set("Unique Matrix Set", "ums", LocalDate.of(2024, 1, 1));
            final CardEntity rich = printing("Filter Matrix", UUID.randomUUID(), set, "rare", 3, "U", false);
            rich.setCardType("Instant");
            rich.setPower("2");
            rich.setToughness("2");
            rich.setCardText("matrix rules");
            rich.setFoil(false);
            rich.setPromo(false);
            rich.setLanguage("en");
            cardRepository.saveAndFlush(rich);

            // When / Then
            final List<CardSearchCriteria> matching = List.of(
                CardSearchCriteria.builder().name("Filter Matrix").type("Instant").build(),
                CardSearchCriteria.builder().name("Filter Matrix").rarity("rare").build(),
                CardSearchCriteria.builder().name("Filter Matrix").colors("U").build(),
                CardSearchCriteria.builder().name("Filter Matrix").cmcMin(1).cmcMax(5).build(),
                CardSearchCriteria.builder().name("Filter Matrix").powerMin("1").powerMax("3").build(),
                CardSearchCriteria.builder().name("Filter Matrix").toughnessMin("1").toughnessMax("3").build(),
                CardSearchCriteria.builder().name("Filter Matrix").textContains("matrix").build(),
                CardSearchCriteria.builder().name("Filter Matrix").isFoil(false).isPromo(false).build(),
                CardSearchCriteria.builder().name("Filter Matrix").language("en").build(),
                CardSearchCriteria.builder().name("Filter Matrix").setId(set.getId()).build());
            for (CardSearchCriteria criteria : matching) {
                final Page<CardEntity> page = uniqueSearch(withUnique(criteria));
                assertThat(page.getContent()).extracting(CardEntity::getId).contains(rich.getId());
            }

            // Invalid numeric filters are ignored, and colourless matching is explicit.
            assertThat(uniqueSearch(withUnique(CardSearchCriteria.builder()
                .name("Filter Matrix").powerMin("bad").powerMax("bad")
                .toughnessMin("bad").toughnessMax("bad").build())).getContent())
                .extracting(CardEntity::getId).contains(rich.getId());
            assertThat(uniqueSearch(withUnique(CardSearchCriteria.builder()
                .name("Filter Matrix").colors("C").build())).getContent()).isEmpty();

            // Every sort column executes and keeps the match.
            for (String sortBy : List.of("name", "cmc", "rarity", "type", "power", "toughness", "set")) {
                final Page<CardEntity> page = uniqueSearch(withUnique(CardSearchCriteria.builder()
                    .name("Filter Matrix").sortBy(sortBy).sortOrder("desc").build()));
                assertThat(page.getContent()).extracting(CardEntity::getId).contains(rich.getId());
            }

            // No filters also exercises the 1=1 branch.
            final Page<CardEntity> all = cardRepository.searchUniqueCardsWithDetailedCriteria(
                CardSearchCriteria.builder().unique(true).build(), PageRequest.of(0, 1));
            assertThat(all.getContent()).hasSize(1);
            assertThat(all.getTotalElements()).isPositive();
        }

        private static CardSearchCriteria withUnique(CardSearchCriteria criteria) {
            return criteria.toBuilder().unique(true).build();
        }

        private CardEntity printing(String name, UUID oracle, SetEntity set, String rarity, int cmc,
                String color, boolean obsolete) {
            final CardEntity card = card(name, "Instant", rarity, cmc, color, "", null, null,
                set != null ? set.getId() : null, false, false, "en");
            card.setOracleId(oracle);
            card.setIsObsolete(obsolete);
            return card;
        }
    }

    @Nested
    @DisplayName("Criteria search")
    class CriteriaSearchTests {

        @Test
        @DisplayName("Should return every card sorted by name when nothing is filtered")
        void shouldReturnAllCardsSortedByName() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().build());

            // Then
            assertThat(names(result)).containsExactly("Counterspell", "Lightning Bolt", "Llanowar Elves", "Mountain",
                    "Serra Angel");
            assertThat(result.getTotalElements()).isEqualTo(5);
        }

        @Test
        @DisplayName("Should paginate and keep the total count of matches")
        void shouldPaginate() {
            // Given
            final Pageable pageable = PageRequest.of(1, 2);

            // When
            final Page<CardEntity> result = cardRepository
                    .searchCardsWithDetailedCriteria(CardSearchCriteria.builder().build(), pageable);

            // Then
            assertThat(result.getContent()).hasSize(2);
            assertThat(result.getTotalElements()).isEqualTo(5);
            assertThat(result.getTotalPages()).isEqualTo(3);
        }

        @Test
        @DisplayName("Should filter by name ignoring case and surrounding text")
        void shouldFilterByName() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().name("LIGHTNING").build());

            // Then
            assertThat(names(result)).containsExactly("Lightning Bolt");
        }

        @Test
        @DisplayName("Should filter by card type")
        void shouldFilterByType() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().type("creature").build());

            // Then
            assertThat(names(result)).containsExactlyInAnyOrder("Llanowar Elves", "Serra Angel");
        }

        @Test
        @DisplayName("Should filter by exact rarity")
        void shouldFilterByRarity() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().rarity("RARE").build());

            // Then
            assertThat(names(result)).containsExactly("Counterspell");
        }

        @Test
        @DisplayName("Should filter by exact color identity set")
        void shouldFilterByColors() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().colors("u").build());

            // Then
            assertThat(names(result)).containsExactly("Counterspell");
        }

        @Test
        @DisplayName("Should match color identity regardless of order without substring false positives")
        void shouldMatchColorsAsExactSet() {
            // Given
            cardRepository.save(card("Absorb", "Instant", "rare", 3, "WU",
                    "Counter target spell. Gain 3 life.", null, null, 2L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().colors("UW").build());

            // Then
            assertThat(names(result)).containsExactly("Absorb");
        }

        @Test
        @DisplayName("Should use normalized color rows for exact, within, and unique search")
        void shouldSearchUsingNormalizedColorIdentityRows() {
            final UUID oracle = UUID.randomUUID();
            final CardEntity oldPrinting = card("Normalized BR", "Instant", "rare", 2, "W",
                    "Imported multicolor card.", null, null, 2L, false, false, "en");
            oldPrinting.setOracleId(oracle);
            oldPrinting.setColorIdentityColors(List.of(CardColor.B, CardColor.R));
            final CardEntity newPrinting = card("Normalized BR", "Instant", "rare", 2, "W",
                    "Imported multicolor card.", null, null, 2L, false, false, "en");
            newPrinting.setOracleId(oracle);
            newPrinting.setColorIdentityColors(List.of(CardColor.B, CardColor.R));
            cardRepository.saveAllAndFlush(List.of(oldPrinting, newPrinting));

            final CardSearchCriteria exact = CardSearchCriteria.builder()
                    .name("Normalized BR").colors("BR").build();
            final CardSearchCriteria withinBlack = CardSearchCriteria.builder()
                    .name("Normalized BR").colors("B").colorsMatch(ColorMatchMode.WITHIN).build();
            final Page<CardEntity> criteriaResults = search(exact);
            final Page<CardEntity> withinResults = search(withinBlack);
            final Page<CardEntity> uniqueResults = uniqueSearch(
                    CardSearchCriteria.builder().name("Normalized BR").colors("BR").unique(true).build());

            assertThat(criteriaResults.getTotalElements()).isEqualTo(2);
            assertThat(names(withinResults)).isEmpty();
            assertThat(uniqueResults.getTotalElements()).isEqualTo(1);
            assertThat(names(uniqueResults)).containsExactly("Normalized BR");
        }

        @Test
        @DisplayName("Should apply compact cards.color_identity when child rows are missing")
        void shouldFallBackToCompactColorIdentityWithoutChildRows() {
            final CardEntity manual = cardRepository.save(card("Manual Color Seed", "Instant", "rare", 2, "WU",
                    "Only compact identity is populated.", null, null, 2L, false, false, "en"));
            manual.setColorIdentityColors(List.of());
            cardRepository.saveAndFlush(manual);

            final Page<CardEntity> exact = search(CardSearchCriteria.builder()
                    .name("Manual Color Seed").colors("UW").build());
            final Page<CardEntity> withinWu = search(CardSearchCriteria.builder()
                    .name("Manual Color Seed").colors("WU").colorsMatch(ColorMatchMode.WITHIN).build());
            final Page<CardEntity> withinW = search(CardSearchCriteria.builder()
                    .name("Manual Color Seed").colors("W").colorsMatch(ColorMatchMode.WITHIN).build());
            final Page<CardEntity> withinRed = search(CardSearchCriteria.builder()
                    .name("Manual Color Seed").colors("R").colorsMatch(ColorMatchMode.WITHIN).build());
            final Page<CardEntity> uniqueExact = uniqueSearch(CardSearchCriteria.builder()
                    .name("Manual Color Seed").colors("WU").unique(true).build());
            final Page<CardEntity> uniqueWithinRed = uniqueSearch(CardSearchCriteria.builder()
                    .name("Manual Color Seed").colors("R").colorsMatch(ColorMatchMode.WITHIN).unique(true).build());

            assertThat(names(exact)).containsExactly("Manual Color Seed");
            assertThat(names(withinWu)).containsExactly("Manual Color Seed");
            assertThat(names(withinW)).isEmpty();
            assertThat(names(withinRed)).isEmpty();
            assertThat(uniqueExact.getTotalElements()).isEqualTo(1);
            assertThat(names(uniqueExact)).containsExactly("Manual Color Seed");
            assertThat(uniqueWithinRed.getTotalElements()).isZero();
        }

        @Test
        @DisplayName("Should not match a single color inside a multicolor identity")
        void shouldNotMatchColorSubstring() {
            // Given
            cardRepository.save(card("Absorb", "Instant", "rare", 3, "WU",
                    "Counter target spell. Gain 3 life.", null, null, 2L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().colors("W").build());

            // Then
            assertThat(names(result)).containsExactly("Serra Angel");
        }

        @Test
        @DisplayName("Should match colorless cards and ignore blank color filters")
        void shouldMatchColorlessCards() {
            // Given
            cardRepository.save(card("Ornithopter", "Artifact", "uncommon", 0, "",
                    "Flying.", "0", "2", 1L, false, false, "en"));
            cardRepository.flush();

            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().colors("C").build())))
                    .containsExactly("Ornithopter");
            assertThat(names(search(CardSearchCriteria.builder().colors("  ").build()))).hasSize(6);
        }

        @Test
        @DisplayName("Should match identities contained in the requested colors")
        void shouldMatchWithinColorIdentity() {
            // Given
            cardRepository.save(card("Ornithopter", "Artifact", "uncommon", 0, "",
                    "Flying.", "0", "2", 1L, false, false, "en"));
            cardRepository.save(card("Absorb", "Instant", "rare", 3, "WU",
                    "Counter target spell. Gain 3 life.", null, null, 2L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder()
                    .colors("WU").colorsMatch(ColorMatchMode.WITHIN).build());

            // Then
            assertThat(names(result))
                    .containsExactly("Absorb", "Counterspell", "Ornithopter", "Serra Angel");
        }

        @Test
        @DisplayName("Should not include a multicolor superset within a mono color")
        void shouldNotIncludeSupersetWithinMonoColor() {
            // Given
            cardRepository.save(card("Ornithopter", "Artifact", "uncommon", 0, "",
                    "Flying.", "0", "2", 1L, false, false, "en"));
            cardRepository.save(card("Absorb", "Instant", "rare", 3, "WU",
                    "Counter target spell. Gain 3 life.", null, null, 2L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder()
                    .colors("W").colorsMatch(ColorMatchMode.WITHIN).build());

            // Then
            assertThat(names(result)).containsExactly("Ornithopter", "Serra Angel");
        }

        @Test
        @DisplayName("Should match the whole non-obsolete catalogue for all colors")
        void shouldMatchAllColorsWithin() {
            // Given
            cardRepository.save(card("Ornithopter", "Artifact", "uncommon", 0, "",
                    "Flying.", "0", "2", 1L, false, false, "en"));
            cardRepository.flush();

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder()
                    .colors("WUBRG").colorsMatch(ColorMatchMode.WITHIN).build());

            // Then
            assertThat(names(result)).hasSize(6);
        }

        @Test
        @DisplayName("Should keep exact as the default and as an explicit mode")
        void shouldKeepExactMode() {
            // Given
            cardRepository.save(card("Absorb", "Instant", "rare", 3, "WU",
                    "Counter target spell. Gain 3 life.", null, null, 2L, false, false, "en"));
            cardRepository.flush();

            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().colors("WU").build())))
                    .containsExactly("Absorb");
            assertThat(names(search(CardSearchCriteria.builder()
                    .colors("WU").colorsMatch(ColorMatchMode.EXACT).build())))
                    .containsExactly("Absorb");
        }

        @Test
        @DisplayName("Should ignore a blank colors filter even with within")
        void shouldIgnoreBlankColorsWithin() {
            assertThat(names(search(CardSearchCriteria.builder()
                    .colors("  ").colorsMatch(ColorMatchMode.WITHIN).build()))).hasSize(5);
        }

        @Test
        @DisplayName("Should filter by mana value range")
        void shouldFilterByCmcRange() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().cmcMin(1).cmcMax(2).build());

            // Then
            assertThat(names(result)).containsExactlyInAnyOrder("Lightning Bolt", "Llanowar Elves", "Counterspell");
        }

        @Test
        @DisplayName("Should filter by set")
        void shouldFilterBySet() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().setId(2L).build());

            // Then
            assertThat(names(result)).containsExactlyInAnyOrder("Llanowar Elves", "Counterspell");
        }

        @Test
        @DisplayName("Should require every comma-separated text term in any order")
        void shouldMatchEveryTextTerm() {
            saveTextFixtures();

            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("target player, draw, discard").build())))
                    .containsExactly("Text Both");
            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("discard, draw, target player").build())))
                    .containsExactly("Text Both");
            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("draw,,discard,").build())))
                    .containsExactly("Text Both");
        }

        @Test
        @DisplayName("Should keep phrase and substring text semantics")
        void shouldKeepPhraseAndSubstringText() {
            saveTextFixtures();

            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("draw a card").build())))
                    .containsExactly("Text Draw");
            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("draw").build())))
                    .containsExactly("Text Both", "Text Draw");
            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("draws").build())))
                    .containsExactly("Text Both");
        }

        @Test
        @DisplayName("Should match LIKE wildcards literally in text terms")
        void shouldMatchTextWildcardsLiterally() {
            saveTextFixtures();

            assertThat(names(search(CardSearchCriteria.builder().textContains("%").build())))
                    .containsExactly("Text Percent");
            assertThat(names(search(CardSearchCriteria.builder().textContains("_").build())))
                    .containsExactly("Text Underscore");
        }

        @Test
        @DisplayName("Should ignore a blank text filter")
        void shouldIgnoreBlankTextFilter() {
            saveTextFixtures();

            assertThat(names(search(CardSearchCriteria.builder().textContains("   ").build())))
                    .hasSize(10);
        }

        @Test
        @DisplayName("Should match a term present only in the combined face text")
        void shouldMatchTextFromAnyFace() {
            cardRepository.save(card("Two Faces", "Creature", "common", 2, "U",
                    "Front rules.\n\nBackFaceTerm rules.", null, null, 1L, false, false, "en"));
            cardRepository.flush();

            assertThat(names(search(CardSearchCriteria.builder()
                    .textContains("backfaceterm").build())))
                    .containsExactly("Two Faces");
        }

        private void saveTextFixtures() {
            cardRepository.save(card("Text Both", "Instant", "common", 1, "R",
                    "Target player draws a card, then discards a card.", null, null, 1L, false, false, "en"));
            cardRepository.save(card("Text Draw", "Instant", "common", 1, "U",
                    "Draw a card.", null, null, 1L, false, false, "en"));
            cardRepository.save(card("Text Discard", "Instant", "common", 1, "B",
                    "Target player discards a card.", null, null, 1L, false, false, "en"));
            cardRepository.save(card("Text Percent", "Instant", "common", 1, "G",
                    "100% pure.", null, null, 1L, false, false, "en"));
            cardRepository.save(card("Text Underscore", "Instant", "common", 1, "W",
                    "under_score.", null, null, 1L, false, false, "en"));
            cardRepository.flush();
        }

        @Test
        @DisplayName("Should filter by text content ignoring case")
        void shouldFilterByText() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().textContains("DAMAGE").build());

            // Then
            assertThat(names(result)).containsExactly("Lightning Bolt");
        }

        @Test
        @DisplayName("Should filter by every requested keyword")
        void shouldFilterByKeywords() {
            // Given
            final CardEntity flying = card("Flying Serpent", "Creature", "rare", 4, "U", "", "3", "3", 1L,
                    false, false, "en");
            flying.setKeywords(List.of("Flying", "Vigilance"));
            final CardEntity trample = card("Trampling Beast", "Creature", "rare", 4, "G", "", "5", "5", 1L,
                    false, false, "en");
            trample.setKeywords(List.of("Trample"));
            cardRepository.saveAllAndFlush(List.of(flying, trample));

            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().keywords("flying").build())))
                    .containsExactly("Flying Serpent");
            assertThat(names(search(CardSearchCriteria.builder().keywords("FLYING, vigilance").build())))
                    .containsExactly("Flying Serpent");
            assertThat(search(CardSearchCriteria.builder().keywords("flying,trample").build()).getContent())
                    .isEmpty();
        }

        @Test
        @DisplayName("Should sort stats numerically and keep non-numeric values last")
        void shouldSortStatsNumerically() {
            // Given
            cardRepository.saveAllAndFlush(List.of(
                    card("Power Two", "Creature", "common", 2, "G", "", "2", "2", 2L, false, false, "en"),
                    card("Power Ten", "Creature", "common", 10, "G", "", "10", "10", 2L, false, false, "en"),
                    card("Power Star", "Creature", "common", 3, "G", "", "*", "*", 2L, false, false, "en"),
                    card("Power Plus", "Creature", "common", 4, "G", "", "1+*", "1+*", 2L, false, false, "en")));

            // When
            final List<String> ascending = names(search(CardSearchCriteria.builder()
                    .name("Power ").sortBy("power").sortOrder("asc").build()));
            final List<String> descending = names(search(CardSearchCriteria.builder()
                    .name("Power ").sortBy("power").sortOrder("desc").build()));

            // Then
            assertThat(ascending.subList(0, 2)).containsExactly("Power Two", "Power Ten");
            assertThat(ascending.subList(2, 4)).containsExactlyInAnyOrder("Power Plus", "Power Star");
            assertThat(descending.subList(0, 2)).containsExactly("Power Ten", "Power Two");
            assertThat(descending.subList(2, 4)).containsExactlyInAnyOrder("Power Plus", "Power Star");
        }

        @Test
        @DisplayName("Should filter by power and toughness")
        void shouldFilterByPowerAndToughness() {
            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().powerMin("2").build())))
                    .containsExactly("Serra Angel");
            assertThat(names(search(CardSearchCriteria.builder().powerMax("1").build())))
                    .containsExactly("Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().toughnessMin("4").build())))
                    .containsExactly("Serra Angel");
            assertThat(names(search(CardSearchCriteria.builder().toughnessMax("1").build())))
                    .containsExactly("Llanowar Elves");
        }

        @Test
        @DisplayName("Should filter power and toughness numerically in Criteria and unique searches")
        void shouldFilterStatsNumericallyInBothSearchPaths() {
            cardRepository.saveAllAndFlush(List.of(
                    card("Range Two", "Creature", "common", 2, "G", "", "2", "2", 2L,
                            false, false, "en"),
                    card("Range Ten", "Creature", "common", 2, "G", "", "10", "10", 2L,
                            false, false, "en"),
                    card("Range Star", "Creature", "common", 2, "G", "", "*", "*", 2L,
                            false, false, "en"),
                    card("Range Plus", "Creature", "common", 2, "G", "", "1+*", "1+*", 2L,
                            false, false, "en")));

            final CardSearchCriteria powerMin = CardSearchCriteria.builder().name("Range")
                    .powerMin("10").build();
            final CardSearchCriteria powerMax = CardSearchCriteria.builder().name("Range")
                    .powerMax("2").build();
            final CardSearchCriteria toughnessMin = CardSearchCriteria.builder().name("Range")
                    .toughnessMin("10").build();
            final CardSearchCriteria toughnessMax = CardSearchCriteria.builder().name("Range")
                    .toughnessMax("2").build();
            final Page<CardEntity> uniquePowerMin = uniqueSearch(powerMin.toBuilder().unique(true).build());
            final Page<CardEntity> uniquePowerMax = uniqueSearch(powerMax.toBuilder().unique(true).build());
            final Page<CardEntity> uniqueToughnessMin = uniqueSearch(toughnessMin.toBuilder().unique(true).build());
            final Page<CardEntity> uniqueToughnessMax = uniqueSearch(toughnessMax.toBuilder().unique(true).build());

            assertThat(names(search(powerMin))).containsExactly("Range Ten");
            assertThat(names(search(powerMax))).containsExactly("Range Two");
            assertThat(names(search(toughnessMin))).containsExactly("Range Ten");
            assertThat(names(search(toughnessMax))).containsExactly("Range Two");
            assertThat(names(uniquePowerMin)).containsExactly("Range Ten");
            assertThat(names(uniquePowerMax)).containsExactly("Range Two");
            assertThat(names(uniqueToughnessMin)).containsExactly("Range Ten");
            assertThat(names(uniqueToughnessMax)).containsExactly("Range Two");
            assertThat(uniquePowerMin.getTotalElements()).isOne();
            assertThat(uniquePowerMax.getTotalElements()).isOne();
            assertThat(uniqueToughnessMin.getTotalElements()).isOne();
            assertThat(uniqueToughnessMax.getTotalElements()).isOne();
        }

        @Test
        @DisplayName("Should build text criteria independent of the default locale")
        void shouldBuildTextCriteriaIndependentOfDefaultLocale() {
            cardRepository.saveAndFlush(card("Range i Card", "Instant", "mythic", 2, "U", "",
                    "2", "2", 2L, false, false, "en"));
            final Locale originalLocale = Locale.getDefault();
            try {
                Locale.setDefault(Locale.forLanguageTag("tr-TR"));
                assertThat(names(search(CardSearchCriteria.builder().name("RANGE I").build())))
                        .containsExactly("Range i Card");
                assertThat(names(search(CardSearchCriteria.builder().name("Range i Card").type("INSTANT").build())))
                        .containsExactly("Range i Card");
                assertThat(names(search(CardSearchCriteria.builder().name("Range i Card").rarity("MYTHIC").build())))
                        .containsExactly("Range i Card");
            } finally {
                Locale.setDefault(originalLocale);
            }
        }

        @Test
        @DisplayName("Should ignore non numeric power and toughness bounds")
        void shouldIgnoreInvalidNumericBounds() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder()
                    .powerMin("abc").powerMax("abc").toughnessMin("x").toughnessMax("x").build());

            // Then - the filters are dropped instead of throwing
            assertThat(result.getTotalElements()).isEqualTo(5);
        }

        @Test
        @DisplayName("Should filter by foil, promo and language")
        void shouldFilterByFlagsAndLanguage() {
            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().isFoil(true).build())))
                    .containsExactly("Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().isPromo(true).build())))
                    .containsExactly("Serra Angel");
            assertThat(names(search(CardSearchCriteria.builder().language("es").build())))
                    .containsExactly("Serra Angel");
        }

        @Test
        @DisplayName("Should return an empty page with zero total when nothing matches")
        void shouldReturnEmptyPage() {
            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().name("nothing here").build());

            // Then
            assertThat(result.getContent()).isEmpty();
            assertThat(result.getTotalElements()).isZero();
        }

        @Test
        @DisplayName("Should sort by the requested column and direction")
        void shouldSortByRequestedColumn() {
            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().sortBy("cmc").sortOrder("desc").build())).get(0))
                    .isEqualTo("Serra Angel");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("type").sortOrder("asc").build()))
                    .subList(0, 2))
                    .containsExactlyInAnyOrder("Serra Angel", "Llanowar Elves");
            // Non-numeric stats are null and always land last.
            assertThat(names(search(CardSearchCriteria.builder().sortBy("power").sortOrder("desc").build()))
                    .subList(0, 2))
                    .containsExactly("Serra Angel", "Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("toughness").sortOrder("asc").build())).get(0))
                    .isEqualTo("Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("set").sortOrder("desc").build()))
                    .subList(0, 2))
                    .containsExactlyInAnyOrder("Llanowar Elves", "Counterspell");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("unknown").build())).get(0))
                    .isEqualTo("Counterspell");
        }

        @Test
        @DisplayName("Should sort in both directions for every column")
        void shouldSortInBothDirections() {
            // When / Then
            assertThat(names(search(CardSearchCriteria.builder().sortBy("name").sortOrder("desc").build())).get(0))
                    .isEqualTo("Serra Angel");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("cmc").sortOrder("asc").build())).get(0))
                    .isEqualTo("Mountain");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("rarity").sortOrder("desc").build())).get(0))
                    .isEqualTo("Counterspell");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("rarity").sortOrder("asc").build())).get(0))
                    .isIn("Lightning Bolt", "Mountain", "Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("type").sortOrder("desc").build())).get(0))
                    .isEqualTo("Mountain");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("power").sortOrder("asc").build())).get(0))
                    .isEqualTo("Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("toughness").sortOrder("asc").build())).get(0))
                    .isEqualTo("Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("toughness").sortOrder("desc").build()))
                    .subList(0, 2))
                    .containsExactly("Serra Angel", "Llanowar Elves");
            assertThat(names(search(CardSearchCriteria.builder().sortBy("set").sortOrder("asc").build())).subList(0, 3))
                    .containsExactlyInAnyOrder("Lightning Bolt", "Mountain", "Serra Angel");
        }

        @Test
        @DisplayName("Should only return cards legal or restricted in the requested format")
        void shouldFilterByFormat() {
            // Given - Counterspell is restricted in the same format
            final CardLegalityEntity restricted = new CardLegalityEntity();
            restricted.setCardId(counterspell.getId());
            restricted.setFormatId(modern.getId());
            restricted.setLegalityStatus("restricted");
            cardLegalityRepository.saveAndFlush(restricted);

            // When
            final Page<CardEntity> result = search(CardSearchCriteria.builder().formatId(modern.getId()).build());

            // Then
            assertThat(names(result)).containsExactlyInAnyOrder("Lightning Bolt", "Counterspell");
        }

        @Test
        @DisplayName("Should hide obsolete cards unless they are explicitly requested")
        void shouldHideObsoleteCardsByDefault() {
            // Given
            final CardEntity obsolete = card("Retired Card", "Instant", "common", 1, "R",
                    "Old template.", null, null, 1L, false, false, "en");
            obsolete.setIsObsolete(true);
            cardRepository.saveAndFlush(obsolete);

            // When
            final Page<CardEntity> hidden = search(CardSearchCriteria.builder().build());
            final Page<CardEntity> included = search(CardSearchCriteria.builder().includeObsolete(true).build());

            // Then
            assertThat(names(hidden)).doesNotContain("Retired Card");
            assertThat(names(included)).contains("Retired Card");
        }
    }

    @Nested
    @DisplayName("Random card query")
    class RandomCardTests {

        @Test
        @DisplayName("Should return the requested number of random cards")
        void shouldReturnRequestedCount() {
            // When
            final List<CardEntity> result = cardRepository.findRandomCards(3, null, null, null);

            // Then
            assertThat(result).hasSize(3);
            assertThat(result).extracting(CardEntity::getId).doesNotHaveDuplicates();
        }

        @Test
        @DisplayName("Should filter random cards by type and rarity")
        void shouldFilterByTypeAndRarity() {
            // When
            final List<CardEntity> creatures = cardRepository.findRandomCards(10, "Creature", null, null);
            final List<CardEntity> rares = cardRepository.findRandomCards(10, null, "rare", null);

            // Then
            assertThat(creatures).extracting(CardEntity::getName)
                    .containsExactlyInAnyOrder("Serra Angel", "Llanowar Elves");
            assertThat(rares).extracting(CardEntity::getName).containsExactly("Counterspell");
        }

        @Test
        @DisplayName("Should filter random cards by format through card legality")
        void shouldFilterByFormat() {
            // When
            final List<CardEntity> result = cardRepository.findRandomCards(10, null, null, modern.getId());

            // Then
            assertThat(result).extracting(CardEntity::getName).containsExactly("Lightning Bolt");
        }

        @Test
        @DisplayName("Should keep only legal and restricted cards in the random format filter")
        void shouldFilterRandomCardsByLegalityStatus() {
            final CardEntity banned = cardRepository.save(card("Random Banned", "Instant", "common", 1, "R",
                    "", null, null, 1L, false, false, "en"));
            final CardEntity notLegal = cardRepository.save(card("Random Not Legal", "Instant", "common", 1, "U",
                    "", null, null, 1L, false, false, "en"));
            final CardEntity restricted = cardRepository.save(card("Random Restricted", "Instant", "common", 1, "B",
                    "", null, null, 1L, false, false, "en"));
            cardLegalityRepository.saveAllAndFlush(List.of(
                    legality(banned.getId(), modern.getId(), "banned"),
                    legality(notLegal.getId(), modern.getId(), "not_legal"),
                    legality(restricted.getId(), modern.getId(), "restricted")));

            final List<CardEntity> result = cardRepository.findRandomCards(10, null, null, modern.getId());

            assertThat(result).extracting(CardEntity::getName)
                    .containsExactlyInAnyOrder("Lightning Bolt", "Random Restricted");
        }

        @Test
        @DisplayName("Should combine type, rarity and format filters")
        void shouldCombineFilters() {
            // When
            final List<CardEntity> match = cardRepository.findRandomCards(10, "Instant", "common", modern.getId());
            final List<CardEntity> mismatch = cardRepository.findRandomCards(10, "Creature", null, modern.getId());

            // Then
            assertThat(match).extracting(CardEntity::getName).containsExactly("Lightning Bolt");
            assertThat(mismatch).isEmpty();
        }

        @Test
        @DisplayName("Should skip obsolete cards in the random query")
        void shouldSkipObsoleteCards() {
            // Given
            final CardEntity obsolete = card("Retired Card", "Instant", "common", 1, "R",
                    "Old template.", null, null, 1L, false, false, "en");
            obsolete.setIsObsolete(true);
            cardRepository.saveAndFlush(obsolete);

            // When
            final List<CardEntity> result = cardRepository.findRandomCards(10, null, null, null);

            // Then
            assertThat(result).hasSize(5).extracting(CardEntity::getName).doesNotContain("Retired Card");
        }

        @Test
        @DisplayName("Should return nothing when the limit is zero")
        void shouldReturnNothingForZeroLimit() {
            // When
            final List<CardEntity> result = cardRepository.findRandomCards(0, null, null, null);

            // Then
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Should bind filters as parameters instead of concatenating SQL")
        void shouldNotConcatenateFiltersIntoTheQuery() {
            // Given - a classic injection payload now treated as a LIKE pattern
            final String payload = "' OR 1=1 --";

            // When
            final List<CardEntity> typeResult = cardRepository.findRandomCards(10, payload, null, null);
            final List<CardEntity> rarityResult = cardRepository.findRandomCards(10, null, payload, null);

            // Then - no match, and the table is still there with all its rows
            assertThat(typeResult).isEmpty();
            assertThat(rarityResult).isEmpty();
            assertThat(cardRepository.count()).isEqualTo(5);
        }
    }

    @Nested
    @DisplayName("Card detail queries")
    class CardDetailQueries {

        @Test
        @DisplayName("Should order legalities by format name")
        void shouldOrderLegalitiesByFormatName() {
            // Given
            final FormatEntity alpha = formatRepository.save(format("Alpha Format"));
            final FormatEntity zeta = formatRepository.save(format("Zeta Format"));
            cardLegalityRepository.save(legality(lightningBolt.getId(), zeta.getId(), "legal"));
            cardLegalityRepository.save(legality(lightningBolt.getId(), alpha.getId(), "banned"));
            cardLegalityRepository.flush();
            // Drop the managed rows whose format association was never populated
            // by the fixture, so the join fetch is exercised like production.
            entityManager.clear();

            // When
            final List<CardLegalityEntity> result = cardLegalityRepository
                    .findAllByCardIdOrdered(lightningBolt.getId());

            // Then
            assertThat(result).extracting(row -> row.getFormat().getName())
                    .containsExactly("Alpha Format", "Modern Search", "Zeta Format");
        }

        @Test
        @DisplayName("Should load faces ordered by index")
        void shouldLoadFacesOrderedByIndex() {
            // Given
            cardFaceRepository.saveAndFlush(face(lightningBolt.getId(), (short) 1, "Back"));
            cardFaceRepository.saveAndFlush(face(lightningBolt.getId(), (short) 0, "Front"));

            // When
            final List<CardFaceEntity> result = cardFaceRepository
                    .findByCardIdInOrderByCardIdAscFaceIndexAsc(List.of(lightningBolt.getId()));

            // Then
            assertThat(result).extracting(CardFaceEntity::getName).containsExactly("Front", "Back");
        }

        @Test
        @DisplayName("Should return rulings newest first for the oracle identity")
        void shouldOrderRulingsNewestFirst() {
            // Given
            final UUID oracleId = lightningBolt.getOracleId();
            cardRulingRepository.save(new CardRulingEntity(oracleId, LocalDate.of(2020, 1, 1), "Older", "wotc"));
            cardRulingRepository.save(new CardRulingEntity(oracleId, LocalDate.of(2024, 1, 1), "Newer", "scryfall"));
            cardRulingRepository.flush();

            // When
            final List<CardRulingEntity> result = cardRulingRepository
                    .findByOracleIdOrderByPublishedAtDescSourceAscCommentAsc(oracleId);

            // Then
            assertThat(result).extracting(CardRulingEntity::getComment).containsExactly("Newer", "Older");
        }

        @Test
        @DisplayName("Should include the current obsolete printing but hide the rest")
        void shouldFilterPrintingsByObsoleteFlag() {
            // Given
            final CardEntity obsoleteCurrent = reprint("Obsolete Current", lightningBolt.getOracleId(), true);
            final CardEntity obsoleteOther = reprint("Obsolete Other", lightningBolt.getOracleId(), true);
            final CardEntity visibleReprint = reprint("Visible Reprint", lightningBolt.getOracleId(), false);
            cardRepository.saveAllAndFlush(List.of(obsoleteCurrent, obsoleteOther, visibleReprint));

            // When - the obsolete card is the one being viewed, so it stays visible
            final Page<CardEntity> result = cardRepository.findPrintingsByOracleId(
                    lightningBolt.getOracleId(), obsoleteCurrent.getId(), "%", PageRequest.of(0, 100));

            // Then
            assertThat(result.getContent()).extracting(CardEntity::getName)
                    .containsExactlyInAnyOrder("Lightning Bolt", "Visible Reprint", "Obsolete Current");
            assertThat(result.getContent()).extracting(CardEntity::getName).doesNotContain("Obsolete Other");
            assertThat(result.getTotalElements()).isEqualTo(3);
        }
    }

    private static FormatEntity format(String name) {
        return FormatEntity.builder().name(name).description("test").build();
    }

    private static CardLegalityEntity legality(Long cardId, Long formatId, String status) {
        final CardLegalityEntity legality = new CardLegalityEntity();
        legality.setCardId(cardId);
        legality.setFormatId(formatId);
        legality.setLegalityStatus(status);
        return legality;
    }

    private static CardFaceEntity face(Long cardId, short index, String name) {
        final CardFaceEntity face = new CardFaceEntity();
        face.setCardId(cardId);
        face.setFaceIndex(index);
        face.setName(name);
        face.setManaCost("");
        face.setFaceData(JsonNodeFactory.instance.objectNode());
        return face;
    }

    private CardEntity reprint(String name, UUID oracleId, boolean obsolete) {
        final CardEntity reprint = card(name, "Instant", "common", 1, "R", "", null, null, 2L, false, false, "en");
        reprint.setOracleId(oracleId);
        reprint.setIsObsolete(obsolete);
        return reprint;
    }
}
