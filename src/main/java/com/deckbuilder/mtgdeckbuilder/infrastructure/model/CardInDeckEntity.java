package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "card_deck")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CardInDeckEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "card_id", nullable = false)
	private Long cardId;

	@Column(name = "deck_id", nullable = false)
	private Long deckId;

	@Column(nullable = false)
	private Integer quantity;

	@Column(nullable = false, length = 20)
	private String section;

	@Builder.Default
	@Column(nullable = false, length = 20)
	private String finish = "nonfoil";

	@Column(name = "added_at", nullable = false)
	private LocalDateTime addedAt;

	@PrePersist
	protected void onCreate() {
		if (this.addedAt == null) {
			this.addedAt = LocalDateTime.now();
		}
		if (this.finish == null) {
			this.finish = "nonfoil";
		}
	}

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "deck_id", insertable = false, updatable = false)
	private DeckEntity deck;
}