package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.CardService;
import com.deckbuilder.mtgdeckbuilder.application.FormatService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.FormatRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.FormatNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.FormatEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.FormatEntity;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchCriteria;
import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import com.deckbuilder.mtgdeckbuilder.model.Format;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
@RequiredArgsConstructor
public class FormatServiceImpl implements FormatService {
	private final FormatRepository formatRepository;
	private final FormatEntityMapper formatEntityMapper;
	private final CardService cardService;

	@Override
	public List<Format> getAll() {
		return this.formatEntityMapper.toModelList(this.formatRepository.findAll());
	}

	@Override
	public Optional<Format> findById(Long id) {
		return this.formatRepository.findById(id).map(this.formatEntityMapper::toModel);
	}

	@Override
	@Transactional
	public Format create(Format format) {
		FormatEntity entity = this.formatEntityMapper.toEntity(format);
		entity = this.formatRepository.save(entity);
		return this.formatEntityMapper.toModel(entity);
	}

	@Override
	@Transactional
	public Format update(Long id, Format format) {
		final FormatEntity entity = this.formatRepository.findById(id)
			.orElseThrow(() -> new FormatNotFoundException(id));
		this.formatEntityMapper.updateEntity(format, entity);
		final FormatEntity saved = this.formatRepository.save(entity);
		return this.formatEntityMapper.toModel(saved);
	}

	@Override
	@Transactional
	public boolean deleteById(Long id) {
		if (!this.formatRepository.existsById(id)) {
			return false;
		}
		this.formatRepository.deleteById(id);
		return true;
	}

	@Override
	public CardSearchResult searchCardsByFormatId(Long formatId, int pageSize, int pageNumber) {
		if (!this.formatRepository.existsById(formatId)) {
			throw new FormatNotFoundException(formatId);
		}
		return this.cardService.searchCardsWithCriteria(CardSearchCriteria.builder().formatId(formatId).build(),
				pageSize, pageNumber);
	}
}
