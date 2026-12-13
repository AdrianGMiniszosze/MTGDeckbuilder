package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.model.CardEntity;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Card import resolution")
class CardImportResolutionIntegrationTest extends PostgresDataJpaTest {

	@Autowired
	private CardRepository cardRepository;

	@Autowired
	private SetRepository setRepository;

	@Test
	@DisplayName("Finds full names, front faces and obsolete printings")
	void shouldFindPrintingsByNames() {
		final SetEntity set = set("Import Set", "IMP", LocalDate.of(2024, 1, 1));
		final CardEntity bolt = card("Lightning Bolt", set, "146", false);
		final CardEntity obsoleteBolt = card("Lightning Bolt", set, "147", true);
		final CardEntity fireIce = card("Fire // Ice", set, "159", false);
		final CardEntity unrelated = card("Counterspell", set, "55", false);
		this.cardRepository.flush();

		final var candidates = this.cardRepository.findPrintingsByNames(Set.of("lightning bolt", "fire"));

		assertThat(candidates).extracting(CardPrintingCandidate::id)
			.contains(bolt.getId(), obsoleteBolt.getId(), fireIce.getId())
			.doesNotContain(unrelated.getId());
	}

	@Test
	@DisplayName("Returns no rows for empty lookups")
	void shouldReturnEmptyForEmptyLookups() {
		assertThat(this.cardRepository.findPrintingsByNames(Set.of())).isEmpty();
		assertThat(this.cardRepository.findPrintingsBySetCodes(Set.of(), Set.of())).isEmpty();
	}

	@Test
	@DisplayName("Finds a printing by exact set code and collector number")
	void shouldFindPrintingBySetAndCollector() {
		final SetEntity set = set("Import Set", "IMP", LocalDate.of(2024, 1, 1));
		final CardEntity bolt = card("Lightning Bolt", set, "146", false);
		card("Lightning Bolt", set, "147", false);
		this.cardRepository.flush();

		final var candidates = this.cardRepository.findPrintingsBySetCodes(Set.of("imp"), Set.of("146"));

		assertThat(candidates).hasSize(1);
		assertThat(candidates.getFirst().id()).isEqualTo(bolt.getId());
		assertThat(candidates.getFirst().setCode()).isEqualTo("IMP");
		assertThat(candidates.getFirst().collectorNumber()).isEqualTo("146");
		assertThat(candidates.getFirst().releasedAt()).isEqualTo(LocalDate.of(2024, 1, 1));
	}

	private SetEntity set(String name, String code, LocalDate releasedAt) {
		final SetEntity set = new SetEntity();
		set.setName(name);
		set.setCode(code);
		set.setReleasedAt(releasedAt);
		return this.setRepository.save(set);
	}

	private CardEntity card(String name, SetEntity set, String collectorNumber, boolean obsolete) {
		final CardEntity card = new CardEntity();
		card.setName(name);
		card.setManaCost("{R}");
		card.setCmc(1);
		card.setColorIdentity("R");
		card.setTypeLine("Instant");
		card.setCardType("Instant");
		card.setRarity("common");
		card.setCardText("Test text");
		card.setImageUrl("http://example.com/card.jpg");
		card.setLanguage("en");
		card.setCardSetId(set.getId());
		card.setCollectorNumber(collectorNumber);
		card.setIsObsolete(obsolete);
		card.setFoil(false);
		card.setGameChanger(false);
		card.setPromo(false);
		card.setVariation(false);
		card.setScryfallId(UUID.randomUUID());
		card.setOracleId(UUID.randomUUID());
		return this.cardRepository.save(card);
	}
}
