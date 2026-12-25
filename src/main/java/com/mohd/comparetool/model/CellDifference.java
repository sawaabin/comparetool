package com.mohd.comparetool.model;

import lombok.Getter;
import lombok.ToString;

/**
 * A single cell that holds a different value in the source and in the target workbook.
 */
@Getter
@ToString
public class CellDifference {

	private final String sheetName;

	private final int rowNumber;

	private final String column;

	private final String sourceValue;

	private final String targetValue;

	public CellDifference(String sheetName, int rowNumber, String column, String sourceValue, String targetValue) {
		this.sheetName = sheetName;
		this.rowNumber = rowNumber;
		this.column = column;
		this.sourceValue = sourceValue;
		this.targetValue = targetValue;
	}

}
