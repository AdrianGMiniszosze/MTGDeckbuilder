package com.deckbuilder.mtgdeckbuilder.contract;

import com.deckbuilder.apigenerator.openapi.api.SetsApi;
import com.deckbuilder.apigenerator.openapi.api.model.PageInfoDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SetDTO;
import com.deckbuilder.apigenerator.openapi.api.model.SetListResponseDTO;
import com.deckbuilder.mtgdeckbuilder.application.SetService;
import com.deckbuilder.mtgdeckbuilder.contract.mapper.SetMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.config.PaginationConfig;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.SetNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequiredArgsConstructor
public class SetController implements SetsApi {
	private final SetService setService;
	private final SetMapper setMapper;
	private final PaginationConfig paginationConfig;

	@Override
	public ResponseEntity<SetListResponseDTO> listSets(
			@RequestParam(name = "q", required = false) String q,
			@RequestParam(name = "pageSize", required = false) Integer pagesize,
			@RequestParam(name = "pageNumber", required = false) Integer pagenumber) {
		final int size = this.paginationConfig.validatePageSize(pagesize);
		final int page = this.paginationConfig.validatePageNumber(pagenumber);
		final var result = this.setService.findAll(size, page, q);
		return ResponseEntity.ok(SetListResponseDTO.builder()
			.sets(this.setMapper.toSetDTOs(result.getSets()))
			.total_count(result.getTotalCount())
			.page_info(PaginationConfig.pageInfo(page, size, result.getTotalCount()))
			.build());
	}

	@Override
	public ResponseEntity<SetDTO> getSetById(Integer id) {
		final var set = this.setService.findById(id.longValue())
				.orElseThrow(() -> new SetNotFoundException(id.longValue()));
		return ResponseEntity.ok(this.setMapper.toSetDTO(set));
	}
}
