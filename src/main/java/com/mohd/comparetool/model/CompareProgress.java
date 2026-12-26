package com.mohd.comparetool.model;

import lombok.Getter;

/**
 * Progress of a running comparison as it is sent to the browser.
 * <p>
 * A file that is currently compared counts as half done, so a job with a single workbook already shows a filled bar
 * instead of staying at zero percent until the very end.
 */
@Getter
public class CompareProgress {

	private final String currentFileName;

	private final int completedFiles;

	private final int totalFiles;

	private final int percentage;

	private final boolean finished;

	private final String errorMessage;

	private final String redirectUrl;

	public CompareProgress(String currentFileName, int completedFiles, int totalFiles, boolean finished,
			String errorMessage, String redirectUrl) {
		this.currentFileName = currentFileName;
		this.completedFiles = completedFiles;
		this.totalFiles = totalFiles;
		this.finished = finished;
		this.errorMessage = errorMessage;
		this.redirectUrl = redirectUrl;
		this.percentage = calculatePercentage(currentFileName, completedFiles, totalFiles, finished, errorMessage);
	}

	private static int calculatePercentage(String currentFileName, int completedFiles, int totalFiles, boolean finished,
			String errorMessage) {
		if (finished && errorMessage == null) {
			return 100;
		}
		if (totalFiles <= 0) {
			return 0;
		}
		double processedFiles = completedFiles + ((currentFileName != null) ? 0.5 : 0);
		return (int) Math.min(99, Math.round(processedFiles * 100.0 / totalFiles));
	}

}
