package com.mohd.comparetool.model;

import lombok.Getter;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Result of comparing all Excel files of a source folder with the files of a target folder.
 */
@Getter
public class FolderComparisonResult {

	private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss");

	private final String sourceFolder;

	private final String targetFolder;

	private final LocalDateTime comparedAt;

	private final List<FileComparisonResult> files;

	public FolderComparisonResult(String sourceFolder, String targetFolder, LocalDateTime comparedAt,
			List<FileComparisonResult> files) {
		this.sourceFolder = sourceFolder;
		this.targetFolder = targetFolder;
		this.comparedAt = comparedAt;
		this.files = List.copyOf(files);
	}

	public int getTotalFiles() {
		return this.files.size();
	}

	public long getMatchCount() {
		return this.files.stream().filter(FileComparisonResult::isMatch).count();
	}

	public long getMismatchCount() {
		return getTotalFiles() - getMatchCount();
	}

	public boolean isAllMatched() {
		return getMismatchCount() == 0;
	}

	public String getComparedAtLabel() {
		return this.comparedAt.format(TIMESTAMP_FORMATTER);
	}

}
