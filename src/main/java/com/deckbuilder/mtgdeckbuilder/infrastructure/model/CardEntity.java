package com.deckbuilder.mtgdeckbuilder.infrastructure.model;

import com.deckbuilder.mtgdeckbuilder.model.CardColor;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "cards")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CardEntity {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "card_name", nullable = false)
	private String name;

	@Column(name = "mana_cost")  // Now nullable
	private String manaCost;

	@Column(nullable = false)
	private Integer cmc;

	@Column(name = "color_identity")  // Now nullable
	private String colorIdentity;

	@Column(name = "type_line", nullable = false)
	private String typeLine;

	@Column(name = "card_type", nullable = false)
	private String cardType;

	@Column(name = "card_supertype")
	private String cardSupertype;

	@Column(nullable = false)
	private String rarity;

	@Column(name = "card_text", nullable = false, columnDefinition = "TEXT")
	private String cardText;

	@Column(name = "flavor_text", columnDefinition = "TEXT")
	private String flavorText;

	private String power;

	private String toughness;

	private String loyalty;

	@Column(name = "copies_limit")
	private Integer copiesLimit;

	@Column(name = "is_obsolete", nullable = false)
	private Boolean isObsolete = false;

	@Column(name = "is_basic_land", nullable = false)
	private Boolean isBasicLand = false;

	@Column(name = "image_url", nullable = false)
	private String imageUrl;

	@Column(name = "art_crop_url")
	private String artCropUrl;

	@Column(name = "layout")
	private String layout;

	@Column(nullable = false)
	private Boolean foil = false;

	@Column(name = "game_changer", nullable = false)
	private Boolean gameChanger = false;

	@Column(name = "related_card_id")
	private Long relatedCardId;

	@Column(name = "parent_card_id")
	private Long parentCardId;

	@Column(nullable = false)
	private String language;

	private String archetype;

	@Column(name = "set_id")
	private Long cardSetId;

	@Column(name = "collector_number")
	private String collectorNumber;

	@Column(name = "scryfall_id")
	private UUID scryfallId;

	@Column(name = "oracle_id")
	private UUID oracleId;

	@Generated(event = EventType.INSERT)
	@Column(name = "imported_at", insertable = false, updatable = false)
	private OffsetDateTime importedAt;

	@Generated(event = { EventType.INSERT, EventType.UPDATE })
	@Column(name = "updated_at", insertable = false, updatable = false)
	private OffsetDateTime updatedAt;

	@Column(precision = 12, scale = 4)
	private BigDecimal usd;

	@Column(name = "usd_foil", precision = 12, scale = 4)
	private BigDecimal usdFoil;

	@Column(name = "usd_etched", precision = 12, scale = 4)
	private BigDecimal usdEtched;

	@Column(precision = 12, scale = 4)
	private BigDecimal eur;

	@Column(name = "eur_foil", precision = 12, scale = 4)
	private BigDecimal eurFoil;

	@Column(name = "eur_etched", precision = 12, scale = 4)
	private BigDecimal eurEtched;

	@Column(precision = 12, scale = 4)
	private BigDecimal tix;

	@Column(name = "price_observed_at")
	private OffsetDateTime priceObservedAt;

	@Column(name = "promo")
	private Boolean promo = false;

	@Column(name = "variation")
	private Boolean variation = false;

	@ElementCollection
	@CollectionTable(name = "card_colors", joinColumns = @JoinColumn(name = "card_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "color", length = 1)
	private List<CardColor> colors;

	@ElementCollection
	@CollectionTable(name = "card_color_identity", joinColumns = @JoinColumn(name = "card_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "color", length = 1)
	private List<CardColor> colorIdentityColors;

	@ElementCollection
	@CollectionTable(name = "card_types", joinColumns = @JoinColumn(name = "card_id"))
	@Column(name = "type")
	private List<String> types;

	@ElementCollection
	@CollectionTable(name = "card_supertypes", joinColumns = @JoinColumn(name = "card_id"))
	@Column(name = "supertype")
	private List<String> supertypes;

	@ElementCollection
	@CollectionTable(name = "card_keywords", joinColumns = @JoinColumn(name = "card_id"))
	@Column(name = "keyword")
	private List<String> keywords;

	@ElementCollection
	@CollectionTable(name = "card_subtypes", joinColumns = @JoinColumn(name = "card_id"))
	@Column(name = "subtype")
	private List<String> subtypes;
}
