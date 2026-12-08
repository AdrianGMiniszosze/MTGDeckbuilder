package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.Set;
import com.deckbuilder.mtgdeckbuilder.model.SetListResult;

import java.util.Optional;

public interface SetService {
	SetListResult findAll(int pageSize, int pageNumber, String q);
	Optional<Set> findById(Long id);
	Set create(Set set);
	Set update(Long id, Set set);
	void deleteById(Long id);
}
