package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One in-app review notification for a deck owner. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {
	private Long id;
	private Long userId;
	private Long deckId;
	private String deckName;
	private String type;
	private String note;
	private LocalDateTime createdAt;
	private LocalDateTime readAt;
}
