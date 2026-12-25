package com.mohd.comparetool.repository;

import com.mohd.comparetool.model.CompareConfiguration;
import org.springframework.data.repository.ListCrudRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JDBC repository of the saved Excel Compare configurations.
 */
public interface CompareConfigurationRepository extends ListCrudRepository<CompareConfiguration, Long> {

	Optional<CompareConfiguration> findBySourceFolderAndTargetFolder(String sourceFolder, String targetFolder);

	List<CompareConfiguration> findAllByOrderBySavedAtDesc();

}
