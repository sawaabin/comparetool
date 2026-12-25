package com.mohd.comparetool.service;

import com.mohd.comparetool.model.CompareConfiguration;

import java.util.List;
import java.util.Optional;

/**
 * Stores and reads the source/target folder combinations that were saved with the "Save configuration" button.
 */
public interface ConfigurationService {

	/**
	 * All saved configurations, newest first.
	 * @return the saved configurations
	 */
	List<CompareConfiguration> findAll();

	/**
	 * Looks up a single saved configuration.
	 * @param configurationId identifier of the configuration
	 * @return the configuration when it exists
	 */
	Optional<CompareConfiguration> findById(long configurationId);

	/**
	 * Saves a folder combination. Saving the same combination twice keeps the existing row instead of creating a
	 * duplicate.
	 * @param sourceFolder source folder of the comparison
	 * @param targetFolder target folder of the comparison
	 * @return the persisted configuration
	 */
	CompareConfiguration save(String sourceFolder, String targetFolder);

	/**
	 * Deletes a saved configuration.
	 * @param configurationId identifier of the configuration
	 * @return {@code true} when a configuration was deleted, {@code false} when it did not exist
	 */
	boolean delete(long configurationId);

}
