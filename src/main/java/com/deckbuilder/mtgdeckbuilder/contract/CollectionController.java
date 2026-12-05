package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.CollectionApi;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionEntryRequestDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionListResponseDTO;
import com.deckbuilder.apigenerator.openapi.api.model.CollectionQuantityUpdateDTO;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.mtgdeckbuilder.application.CollectionService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.CollectionMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.security.CurrentActorProvider;
import com.deckbuilder.mtgdeckbuilder.model.Actor;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntry;
import com.deckbuilder.mtgdeckbuilder.model.CollectionEntryResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionListResult;
import com.deckbuilder.mtgdeckbuilder.model.CollectionSearchCriteria;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CollectionController implements CollectionApi {

	private final CollectionService collectionService;
	private final CollectionMapper collectionMapper;
	private final CurrentActorProvider currentActorProvider;
	private final PaginationConfig paginationConfig;

	@Override
	public ResponseEntity<CollectionListResponseDTO> listCollection(
			@RequestParam(name = "pagesize", required = false) Integer pagesize,
			@RequestParam(name = "pagenumber", required = false) Integer pagenumber,
			@RequestParam(name = "search", required = false) String search,
			@RequestParam(name = "set", required = false) String set,
			@RequestParam(name = "rarity", required = false) String rarity,
			@RequestParam(name = "finish", required = false) String finish,
			@RequestParam(name = "condition", required = false) String condition,
			@RequestParam(name = "language", required = false) String language,
			@RequestParam(name = "sort", required = false) String sort,
			@RequestParam(name = "direction", required = false) String direction) {
		final Actor actor = this.currentActorProvider.requireActor();
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int page = this.paginationConfig.validatePageNumber(pagenumber);

		final CollectionSearchCriteria criteria = CollectionSearchCriteria.builder()
			.userId(actor.userId())
			.search(search)
			.set(set)
			.rarity(rarity)
			.finish(finish)
			.condition(condition)
			.language(language)
			.sort(sort)
			.direction(direction)
			.build();

		final CollectionListResult result = this.collectionService.getCollection(criteria, size, page);
		final CollectionListResponseDTO body = CollectionListResponseDTO.builder()
			.collection(this.collectionMapper.toDtoList(result.getEntries()))
			.page_info(pageInfo(page, size, result.getTotalEntries()))
			.total_entries(result.getTotalEntries())
			.total_cards(result.getTotalCards())
			.build();

		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
	}

	@Override
	public ResponseEntity<CollectionEntryDTO> addCollectionEntry(
			@RequestBody CollectionEntryRequestDTO collectionEntryRequestDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final CollectionEntry input = this.collectionMapper.toModel(collectionEntryRequestDTO);
		final CollectionEntryResult result = this.collectionService.addEntry(actor.userId(), input);
		final HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;

		return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
			.body(this.collectionMapper.toDto(result.entry()));
	}

	@Override
	public ResponseEntity<CollectionEntryDTO> updateCollectionEntry(@PathVariable("id") Integer id,
			@RequestBody CollectionQuantityUpdateDTO collectionQuantityUpdateDTO) {
		final Actor actor = this.currentActorProvider.requireActor();
		final CollectionEntry updated = this.collectionService.updateQuantity(actor.userId(), id.longValue(),
				collectionQuantityUpdateDTO.getQuantity());

		return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(this.collectionMapper.toDto(updated));
	}

	@Override
	public ResponseEntity<Void> deleteCollectionEntry(@PathVariable("id") Integer id) {
		final Actor actor = this.currentActorProvider.requireActor();
		this.collectionService.deleteEntry(actor.userId(), id.longValue());
		return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
	}

	private static PageInfoDTO pageInfo(int pageNumber, int pageSize, int totalCount) {
		final int totalPages = pageSize <= 0 ? 0 : (int) Math.ceil((double) totalCount / pageSize);
		return PageInfoDTO.builder()
			.current_page(pageNumber)
			.page_size(pageSize)
			.total_pages(totalPages)
			.has_next_page((pageNumber + 1) * pageSize < totalCount)
			.has_previous_page(pageNumber > 0)
			.build();
	}
}
