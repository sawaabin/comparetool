package com.mohd.comparetool.service;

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
	FolderComparisonResult compareFolders(String sourceFolder, String targetFolder);

}
