package com.mohd.comparetool.model;

import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.PersistenceCreator;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Persisted source/target folder combination that can be reused for a comparison.
 * <p>
 * The table is created by {@code schema.sql} and the entity is stored with Spring Data JDBC.
 */
@Getter
@Table("compare_configuration")
public class CompareConfiguration {

	private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss");

	@Id
	@Column("id")
	private final Long id;

	@Column("source_folder")
	private final String sourceFolder;

	@Column("target_folder")
	private final String targetFolder;

	@Column("saved_at")
	private final LocalDateTime savedAt;

	@PersistenceCreator
	public CompareConfiguration(Long id, String sourceFolder, String targetFolder, LocalDateTime savedAt) {
		this.id = id;
		this.sourceFolder = sourceFolder;
		this.targetFolder = targetFolder;
		this.savedAt = savedAt;
	}

	public static CompareConfiguration of(String sourceFolder, String targetFolder) {
		return new CompareConfiguration(null, sourceFolder, targetFolder, LocalDateTime.now());
	}

	public String getSavedAtLabel() {
		return (this.savedAt != null) ? this.savedAt.format(TIMESTAMP_FORMATTER) : "";
	}

}
