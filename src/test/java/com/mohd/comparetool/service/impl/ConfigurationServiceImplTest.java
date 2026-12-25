package com.mohd.comparetool.service.impl;

import com.mohd.comparetool.model.CompareConfiguration;
import com.mohd.comparetool.repository.CompareConfigurationRepository;
import com.mohd.comparetool.service.ConfigurationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that the source/target configuration is really stored in the table that is created by {@code schema.sql}.
 */
@SpringBootTest
class ConfigurationServiceImplTest {

	@Autowired
	private ConfigurationService configurationService;

	@Autowired
	private CompareConfigurationRepository repository;

	@Test
	void savePersistsTheFolderConfiguration() {
		CompareConfiguration saved = this.configurationService.save("C:\\reports\\source", "C:\\reports\\target");

		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getSourceFolder()).isEqualTo("C:\\reports\\source");
		assertThat(saved.getTargetFolder()).isEqualTo("C:\\reports\\target");
		assertThat(saved.getSavedAt()).isNotNull();
		assertThat(this.repository.findById(saved.getId())).isPresent();
	}

	@Test
	void saveTrimsTheFolderNames() {
		CompareConfiguration saved = this.configurationService.save("  C:\\trim-source  ", "  C:\\trim-target  ");

		assertThat(saved.getSourceFolder()).isEqualTo("C:\\trim-source");
		assertThat(saved.getTargetFolder()).isEqualTo("C:\\trim-target");
		assertThat(this.repository.findBySourceFolderAndTargetFolder("C:\\trim-source", "C:\\trim-target"))
			.isPresent();
	}

	@Test
	void saveKeepsTheExistingRowForTheSameFolderCombination() {
		CompareConfiguration first = this.configurationService.save("C:\\duplicate-source", "C:\\duplicate-target");
		CompareConfiguration second = this.configurationService.save("C:\\duplicate-source", "C:\\duplicate-target");

		assertThat(second.getId()).isEqualTo(first.getId());
		assertThat(this.repository.findAllByOrderBySavedAtDesc())
			.extracting(CompareConfiguration::getId)
			.containsOnlyOnce(first.getId());
	}

	@Test
	void findAllReturnsTheSavedConfigurations() {
		CompareConfiguration saved = this.configurationService.save("C:\\list-source", "C:\\list-target");

		assertThat(this.configurationService.findAll()).extracting(CompareConfiguration::getId)
			.contains(saved.getId());
	}

	@Test
	void deleteRemovesTheConfiguration() {
		CompareConfiguration saved = this.configurationService.save("C:\\delete-source", "C:\\delete-target");

		assertThat(this.configurationService.delete(saved.getId())).isTrue();
		assertThat(this.configurationService.findById(saved.getId())).isEmpty();
		assertThat(this.repository.findById(saved.getId())).isEmpty();
	}

	@Test
	void deleteReturnsFalseForAnUnknownConfiguration() {
		assertThat(this.configurationService.delete(999_999L)).isFalse();
	}

	@Test
	void findByIdReturnsEmptyForAnUnknownConfiguration() {
		assertThat(this.configurationService.findById(999_999L)).isEmpty();
	}

	@Test
	void saveRejectsBlankFolders() {
		assertThatThrownBy(() -> this.configurationService.save(" ", "C:\\target"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("Both the source folder and the target folder are required");
	}

}
