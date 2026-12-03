package com.deckbuilder.mtgdeckbuilder.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class Set {
	private Long id;
	private String name;
	private String code;
	private String type;
	private LocalDate releasedAt;
	private Integer baseSetSize;
	private Integer totalSetSize;
	private Boolean isDigital;
	private Boolean isFoilOnly;
	private Boolean isNonFoilOnly;
}