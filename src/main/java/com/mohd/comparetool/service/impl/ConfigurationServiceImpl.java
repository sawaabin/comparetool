package com.mohd.comparetool.service.impl;

import com.mohd.comparetool.model.CompareConfiguration;
import com.mohd.comparetool.repository.CompareConfigurationRepository;
import com.mohd.comparetool.service.ConfigurationService;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * Default {@link ConfigurationService} implementation backed by the Spring Data JDBC repository.
 */
@Service
public class ConfigurationServiceImpl implements ConfigurationService {

	private final CompareConfigurationRepository repository;

	public ConfigurationServiceImpl(CompareConfigurationRepository repository) {
		this.repository = repository;
	}

	@Override
	public List<CompareConfiguration> findAll() {
		return this.repository.findAllByOrderBySavedAtDesc();
	}

	@Override
	public Optional<CompareConfiguration> findById(long configurationId) {
		return (configurationId > 0) ? this.repository.findById(configurationId) : Optional.empty();
	}

	@Override
	public CompareConfiguration save(String sourceFolder, String targetFolder) {
		String source = (sourceFolder != null) ? sourceFolder.strip() : "";
		String target = (targetFolder != null) ? targetFolder.strip() : "";
		if (source.isEmpty() || target.isEmpty()) {
			throw new IllegalArgumentException("Both the source folder and the target folder are required.");
		}
		return this.repository.findBySourceFolderAndTargetFolder(source, target)
			.orElseGet(() -> this.repository.save(CompareConfiguration.of(source, target)));
	}

	@Override
	public boolean delete(long configurationId) {
		if (configurationId <= 0 || !this.repository.existsById(configurationId)) {
			return false;
		}
		this.repository.deleteById(configurationId);
		return true;
	}

}
