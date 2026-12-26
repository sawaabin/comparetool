package com.mohd.comparetool.model;

import lombok.Getter;

import java.util.List;

/**
 * Comparison outcome of one workbook. A workbook is identified by its file name; when it only exists in one of the
 * two folders, the name of the missing side stays {@code null}.
 * <p>
 * Workbooks are paired by name ignoring numbers, so the source file name can differ from the target file name. In that
 * case {@link #getPairingNote()} explains how the two files were matched.
 * <p>
 * Every sheet of both workbooks is compared; {@link #getDifferenceCount()} and {@link #getRowDifferenceCount()} are the
 * exact totals over all sheets. {@link #getDifferences()} only holds the first differences of each sheet, so a workbook
 * whose first sheet differs in thousands of cells still reports the differences of its later sheets.
 */
@Getter
public class FileComparisonResult {

	private final String sourceFileName;

	private final String targetFileName;

	private final List<CellDifference> differences;

	private final List<String> notes;

	private final String pairingNote;

	private final boolean detailsTruncated;

	private final int differenceCount;

	private final int rowDifferenceCount;

	public FileComparisonResult(String sourceFileName, String targetFileName, List<CellDifference> differences,
			List<String> notes, boolean detailsTruncated) {
		this(sourceFileName, targetFileName, differences, notes, null, detailsTruncated);
	}

	public FileComparisonResult(String sourceFileName, String targetFileName, List<CellDifference> differences,
			List<String> notes, String pairingNote, boolean detailsTruncated) {
		this(sourceFileName, targetFileName, differences, notes, pairingNote, detailsTruncated, differences.size(),
				countRows(differences));
	}

	public FileComparisonResult(String sourceFileName, String targetFileName, List<CellDifference> differences,
			List<String> notes, String pairingNote, boolean detailsTruncated, int differenceCount,
			int rowDifferenceCount) {
		this.sourceFileName = sourceFileName;
		this.targetFileName = targetFileName;
		this.differences = List.copyOf(differences);
		this.notes = List.copyOf(notes);
		this.pairingNote = pairingNote;
		this.detailsTruncated = detailsTruncated;
		this.differenceCount = differenceCount;
		this.rowDifferenceCount = rowDifferenceCount;
	}

	public CompareStatus getStatus() {
		return this.differenceCount == 0 && notes.isEmpty() ? CompareStatus.MATCH : CompareStatus.MISMATCH;
	}

	public boolean isMatch() {
		return getStatus() == CompareStatus.MATCH;
	}

	/**
	 * Short text used by the result table to explain the status.
	 * @return a human readable summary of the comparison
	 */
	public String getSummary() {
		if (isMatch()) {
			return "Identical content";
		}
		if (this.sourceFileName == null) {
			return "File is missing in the source folder";
		}
		if (this.targetFileName == null) {
			return "File is missing in the target folder";
		}
		if (this.differenceCount == 0) {
			return "Workbook structure differs";
		}
		String summary = this.differenceCount + (this.differenceCount == 1 ? " cell differs" : " cells differ");
		return this.detailsTruncated ? summary + " (" + this.differences.size() + " shown)" : summary;
	}

	private static int countRows(List<CellDifference> differences) {
		return (int) differences.stream()
			.map(difference -> difference.getSheetName() + '#' + difference.getRowNumber())
			.distinct()
			.count();
	}

}

