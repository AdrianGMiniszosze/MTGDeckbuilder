package com.deckbuilder.mtgdeckbuilder.infrastructure;

import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.InvalidQueryParameterException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Text search terms parser")
class TextSearchTermsTest {

	@Test
	@DisplayName("Should ignore null, blank, empty and whitespace terms")
	void shouldIgnoreEmptyTerms() {
		assertThat(TextSearchTerms.parse(null)).isEmpty();
		assertThat(TextSearchTerms.parse("   ")).isEmpty();
		assertThat(TextSearchTerms.parse(",,,,")).isEmpty();
		assertThat(TextSearchTerms.parse("draw,,  ,discard,")).containsExactly("draw", "discard");
	}

	@Test
	@DisplayName("Should keep spaces inside a term as a phrase")
	void shouldKeepPhrases() {
		assertThat(TextSearchTerms.parse("draw a card")).containsExactly("draw a card");
		assertThat(TextSearchTerms.parse("target player, draw a card"))
			.containsExactly("target player", "draw a card");
	}

	@Test
	@DisplayName("Should deduplicate repeated terms case-insensitively")
	void shouldDeduplicateTerms() {
		assertThat(TextSearchTerms.parse("Draw, draw, DISCARD, discard"))
			.containsExactly("Draw", "DISCARD");
	}

	@Test
	@DisplayName("Should accept ten terms")
	void shouldAcceptTenTerms() {
		final List<String> terms = TextSearchTerms.parse("a,b,c,d,e,f,g,h,i,j");
		assertThat(terms).hasSize(10);
	}

	@Test
	@DisplayName("Should reject more than ten distinct terms")
	void shouldRejectTooManyTerms() {
		assertThatThrownBy(() -> TextSearchTerms.parse("a,b,c,d,e,f,g,h,i,j,k"))
			.isInstanceOf(InvalidQueryParameterException.class)
			.hasMessageContaining("at most 10");
	}

	@Test
	@DisplayName("Should not count duplicate terms toward the limit")
	void shouldNotCountDuplicatesTowardLimit() {
		assertThat(TextSearchTerms.parse("a,a,b,b,c,c,d,d,e,e,f,f,g,g,h,h,i,i,j,j"))
			.containsExactly("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
	}
}
