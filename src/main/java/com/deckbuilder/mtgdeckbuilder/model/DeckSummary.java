package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Lightweight deck list row: metadata plus section totals, without card rows.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DeckSummary {
	private Long id;
	private Long userId;
	private String ownerUsername;
	private String deckName;
	private Long formatId;
	private Long folderId;
	private Long coverCardId;
	private String coverArtCropUrl;
	private DeckStatus status;
	private Boolean isPrivate;
	private LocalDateTime submittedAt;
	private Integer errorCount;
	private Integer warningCount;
	private ValidationStatus validationStatus;
	private LocalDateTime created;
	private LocalDateTime modified;
	private int mainCount;
	private int sideboardCount;
	private int maybeboardCount;
}
