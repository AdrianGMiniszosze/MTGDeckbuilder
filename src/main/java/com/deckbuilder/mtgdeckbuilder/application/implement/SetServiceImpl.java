package com.deckbuilder.mtgdeckbuilder.application.implement;

import com.deckbuilder.mtgdeckbuilder.application.SetService;
import com.deckbuilder.mtgdeckbuilder.infrastructure.SetRepository;
import com.deckbuilder.mtgdeckbuilder.infrastructure.exception.SetNotFoundException;
import com.deckbuilder.mtgdeckbuilder.infrastructure.mapper.SetEntityMapper;
import com.deckbuilder.mtgdeckbuilder.infrastructure.model.SetEntity;
import com.deckbuilder.mtgdeckbuilder.model.Set;
import com.deckbuilder.mtgdeckbuilder.model.SetListResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SetServiceImpl implements SetService {
	private final SetRepository setRepository;
	private final SetEntityMapper setEntityMapper;

	@Override
	@Transactional(readOnly = true)
	public SetListResult findAll(int pageSize, int pageNumber, String q) {
		final Pageable pageable = PageRequest.of(pageNumber, pageSize);
		final String pattern = likePattern(q);
		final Page<SetEntity> page = pattern == null
				? this.setRepository.findAllOrdered(pageable)
				: this.setRepository.searchOrdered(pattern, pageable);
		return SetListResult.of(this.setEntityMapper.toModelList(page.getContent()),
				(int) page.getTotalElements());
	}

	/**
	 * Normalizes the query and escapes LIKE metacharacters so {@code %} and
	 * {@code _} are matched literally. Returns null when there is no search.
	 */
	static String likePattern(String q) {
		if (q == null) {
			return null;
		}
		final String trimmed = q.trim();
		if (trimmed.isEmpty()) {
			return null;
		}
		final String escaped = trimmed
			.replace("\\", "\\\\")
			.replace("%", "\\%")
			.replace("_", "\\_");
		return "%" + escaped.toLowerCase(Locale.ROOT) + "%";
	}

	@Override
	public Optional<Set> findById(Long id) {
		return this.setRepository.findById(id).map(this.setEntityMapper::toModel);
	}

	public Optional<Set> findByName(String name) {
		return this.setRepository.findByName(name).map(this.setEntityMapper::toModel);
	}

	@Override
	@Transactional
	public Set create(Set set) {
		SetEntity entity = this.setEntityMapper.toEntity(set);
		entity = this.setRepository.save(entity);
		return this.setEntityMapper.toModel(entity);
	}

	@Override
	@Transactional
	public Set update(Long id, Set set) {
		if (!this.setRepository.existsById(id)) {
			throw new SetNotFoundException(id);
		}
		SetEntity entity = this.setEntityMapper.toEntity(set);
		entity.setId(id);
		entity = this.setRepository.save(entity);
		return this.setEntityMapper.toModel(entity);
	}

	@Override
	@Transactional
	public void deleteById(Long id) {
		this.setRepository.deleteById(id);
	}
}