package com.mohd.comparetool.model;

/**
 * Result of comparing a single workbook of the source folder with its counterpart in the target folder.
 */
public enum CompareStatus {

	/**
	 * Both files exist and every compared cell has the same value.
	 */
	MATCH,

	/**
	 * The files differ (cell values, sheets, rows or a file is missing in one of the folders).
	 */
	MISMATCH

}
