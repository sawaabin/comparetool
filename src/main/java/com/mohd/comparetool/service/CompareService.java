package com.mohd.comparetool.service;

import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;

/**
 * Compares Excel workbooks of two folders.
 */
public interface CompareService {

	/**
	 * Compares every Excel workbook of the source folder with the same-named workbook of the target folder.
	 * All sheets are compared row by row and every cell of a row is compared, so the returned result contains the
	 * complete list of differences (up to a sane upper bound) instead of stopping at the first mismatch.
	 * @param sourceFolder absolute path of the folder that contains the original workbooks
	 * @param targetFolder absolute path of the folder that contains the workbooks to verify
	 * @return the comparison result of all files found in both folders
	 * @throws CompareException when a folder is missing or cannot be read
	 */
	default FolderComparisonResult compareFolders(String sourceFolder, String targetFolder) {
		return compareFolders(sourceFolder, targetFolder, CompareProgressListener.NONE);
	}

	/**
	 * Compares every Excel workbook of both folders and reports every compared file to the listener, so a progress bar
	 * can show the current file name and the percentage of completion.
	 * @param sourceFolder absolute path of the folder that contains the original workbooks
	 * @param targetFolder absolute path of the folder that contains the workbooks to verify
	 * @param listener receiver of the progress updates, use {@link CompareProgressListener#NONE} to ignore them
	 * @return the comparison result of all files found in both folders
	 * @throws CompareException when a folder is missing or cannot be read
	 */
	FolderComparisonResult compareFolders(String sourceFolder, String targetFolder, CompareProgressListener listener);

	/**
	 * Re-runs the comparison of a single file pair, for example after the workbooks were changed on disk. The pair is
	 * looked up by its name ignoring numbers, so a file that was added to one of the folders is picked up as well.
	 * @param sourceFolder absolute path of the source folder of the original comparison
	 * @param targetFolder absolute path of the target folder of the original comparison
	 * @param sourceFileName name of the source file of the pair, may be {@code null} when it was missing
	 * @param targetFileName name of the target file of the pair, may be {@code null} when it was missing
	 * @return the refreshed comparison of that single file
	 * @throws CompareException when a folder is invalid or no file with the same name exists anymore
	 */
	default FileComparisonResult compareFile(String sourceFolder, String targetFolder, String sourceFileName,
			String targetFileName) {
		return compareFile(sourceFolder, targetFolder, sourceFileName, targetFileName, CompareProgressListener.NONE);
	}

	/**
	 * Re-runs the comparison of a single file pair and reports the file to the listener, so a progress bar can show its
	 * name and the percentage of completion.
	 * @param sourceFolder absolute path of the source folder of the original comparison
	 * @param targetFolder absolute path of the target folder of the original comparison
	 * @param sourceFileName name of the source file of the pair, may be {@code null} when it was missing
	 * @param targetFileName name of the target file of the pair, may be {@code null} when it was missing
	 * @param listener receiver of the progress updates, use {@link CompareProgressListener#NONE} to ignore them
	 * @return the refreshed comparison of that single file
	 * @throws CompareException when a folder is invalid or no file with the same name exists anymore
	 */
	FileComparisonResult compareFile(String sourceFolder, String targetFolder, String sourceFileName,
			String targetFileName, CompareProgressListener listener);

}
