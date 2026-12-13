package com.deckbuilder.mtgdeckbuilder.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * Criteria object for advanced card search functionality
 */
@Data
@Builder(toBuilder = true)
public class CardSearchCriteria {
    private String name;
    private String type;
    private String rarity;
    private String colors;
    private ColorMatchMode colorsMatch;
    private Integer cmcMin;
    private Integer cmcMax;
    private String powerMin;
    private String powerMax;
    private String toughnessMin;
    private String toughnessMax;
    private Long setId;
    private Long formatId;
    private String textContains;
    private List<String> textTerms;
    private String keywords;
    private Boolean isFoil;
    private Boolean isPromo;
    private String language;
    private String sortBy;
    private String sortOrder;
    private Boolean includeObsolete;
    private Boolean unique;
    private Boolean commanderOnly;
}
