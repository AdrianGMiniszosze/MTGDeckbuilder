package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.FormatsApi;
import com.deckbuilder.apigenerator.openapi.api.model.CardDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CardSearchResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.FormatDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.mtgdeckbuilder.application.FormatService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CardMapper;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.FormatMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class FormatController implements FormatsApi {
	private final FormatService formatService;
	private final FormatMapper formatMapper;
	private final CardMapper cardMapper;
	private final PaginationConfig paginationConfig;

	@Override
	public ResponseEntity<List<FormatDTO>> listFormats(Integer pagesize, Integer pagenumber) {
		final var formats = this.formatService.getAll();
		return ResponseEntity.ok(this.formatMapper.toDtoList(formats));
	}

	@Override
	public ResponseEntity<FormatDTO> getFormatById(Integer id) {
		final var format = this.formatService.findById(id.longValue())
				.orElseThrow(() -> new FormatNotFoundException(id.longValue()));
		return ResponseEntity.ok(this.formatMapper.toDto(format));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<FormatDTO> createFormat(@Valid FormatDTO formatDTO) {
		final var format = this.formatMapper.toModel(formatDTO);
		final var created = this.formatService.create(format);
		return ResponseEntity.status(HttpStatus.CREATED).body(this.formatMapper.toDto(created));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<FormatDTO> updateFormat(Integer id, @Valid FormatDTO formatDTO) {
		final var format = this.formatMapper.toModel(formatDTO);
		final var updated = this.formatService.update(id.longValue(), format);
		return ResponseEntity.ok(this.formatMapper.toDto(updated));
	}

	@Override
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteFormat(Integer id) {
		final boolean deleted = this.formatService.deleteById(id.longValue());
		if (!deleted) {
			throw new FormatNotFoundException(id.longValue());
		}
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<CardSearchResponseDTO> listCardsForFormat(Integer id,
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber) {
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int pageNumber = this.paginationConfig.validatePageNumber(pagenumber);
		final CardSearchResult result = this.formatService.searchCardsByFormatId(id.longValue(), size, pageNumber);
		final List<CardDTO> cardDtos = result.getCards().stream().map(this.cardMapper::toDto).toList();
		return ResponseEntity.ok(CardSearchResponseDTO.builder()
			.cards(cardDtos)
			.total_count(result.getTotalCount())
			.page_info(PaginationConfig.pageInfo(pageNumber, size, result.getTotalCount()))
			.build());
	}
}
