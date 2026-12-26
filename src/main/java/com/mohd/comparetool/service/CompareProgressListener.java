package com.mohd.comparetool.service;

/**
 * Reports the files a comparison is working on, so the pages can show a progress bar with the file that is currently
 * read and the percentage of completion.
 * <p>
 * A comparison first announces how many files will be compared ({@link #onFilesDiscovered(int)}) and then reports every
 * single file right before it is read ({@link #onFileStarted(String, int, int)}).
 */
public interface CompareProgressListener {

	/**
	 * Listener that ignores every progress update.
	 */
	CompareProgressListener NONE = new CompareProgressListener() {
	};

	/**
	 * Called once the folders were read and the number of file pairs is known.
	 * @param totalFiles number of files that will be compared
	 */
	default void onFilesDiscovered(int totalFiles) {
	}

	/**
	 * Called before one file pair is compared.
	 * @param fileLabel name of the file, or "source file &rarr; target file" when both names differ
	 * @param completedFiles number of files that were already compared
	 * @param totalFiles number of files that will be compared in total
	 */
	default void onFileStarted(String fileLabel, int completedFiles, int totalFiles) {
	}

}
