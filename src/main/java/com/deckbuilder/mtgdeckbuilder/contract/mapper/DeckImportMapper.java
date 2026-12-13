package com.deckbuilder.mtgdeckbuilder.contract.mapper;

import com.deckbuilder.apigenerator.openapi.api.model.DeckImportIssueDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.DeckImportSummaryDTO;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportIssue;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportResult;
import com.deckbuilder.mtgdeckbuilder.model.DeckImportSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface DeckImportMapper {

	@Mapping(source = "dryRun", target = "dry_run")
	@Mapping(target = "deck", ignore = true)
	DeckImportResponseDTO toResponse(DeckImportResult result);

	DeckImportSummaryDTO toSummary(DeckImportSummary summary);

	List<DeckImportIssueDTO> toIssueDTOs(List<DeckImportIssue> issues);

	DeckImportIssueDTO toIssueDTO(DeckImportIssue issue);
}
