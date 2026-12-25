package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.model.CanonicalTagDTO;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CanonicalCardTagMapper;
import com.deckbuilder.mtgdeckbuilder.model.CanonicalCardTag;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CanonicalCardTagMapperTest {

	private final CanonicalCardTagMapper mapper = new CanonicalCardTagMapper();

	@Test
	void mapsMergedIntoIdWhenPresent() {
		final UUID mergedIntoId = UUID.randomUUID();
		final OffsetDateTime now = OffsetDateTime.now();
		final CanonicalCardTag tag = new CanonicalCardTag(UUID.randomUUID(), "burn", "Burn",
				"Deals damage.", "effect", "public", "merged", mergedIntoId, List.of("damage"), 2L,
				"admin", "admin", now, now);

		final CanonicalTagDTO dto = this.mapper.toDto(tag);

		assertThat(dto.getLabel()).isEqualTo("Burn");
		assertThat(dto.getMerged_into_id()).isEqualTo(mergedIntoId.toString());
	}
}
