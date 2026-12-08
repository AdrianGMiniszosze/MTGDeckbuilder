package com.deckbuilder.mtgdeckbuilder.application;

import com.deckbuilder.mtgdeckbuilder.model.CardSearchResult;
import com.deckbuilder.mtgdeckbuilder.model.Format;

import java.util.List;
import java.util.Optional;

/**
 * Service interface for managing MTG formats and format-related operations.
 */
public interface FormatService {

	/**
	 * Retrieves all formats.
	 *
	 * @return list of all formats
	 */
	List<Format> getAll();

	/**
	 * Finds a format by its ID.
	 *
	 * @param id
	 *            the format ID
	 * @return optional containing the format if found
	 */
	Optional<Format> findById(Long id);

	/**
	 * Creates a new format.
	 *
	 * @param format
	 *            the format to create
	 * @return the created format
	 */
	Format create(Format format);

	/**
	 * Updates an existing format.
	 *
	 * @param id
	 *            the format ID
	 * @param format
	 *            the updated format data
	 * @return the updated format
	 */
	Format update(Long id, Format format);

	/**
	 * Deletes a format by its ID.
	 *
	 * @param id
	 *            the format ID
	 * @return true if deleted, false if not found
	 */
	boolean deleteById(Long id);

	/**
	 * Retrieves legal cards for a format with the total count for pagination.
	 */
	CardSearchResult searchCardsByFormatId(Long formatId, int pageSize, int pageNumber);
}
