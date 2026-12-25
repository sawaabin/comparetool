package com.mohd.comparetool.model;

import lombok.Getter;

import java.util.List;

/**
 * Comparison outcome of one workbook. A workbook is identified by its file name; when it only exists in one of the
 * two folders, the name of the missing side stays {@code null}.
 * <p>
 * Workbooks are paired by name ignoring numbers, so the source file name can differ from the target file name. In that
 * case {@link #getPairingNote()} explains how the two files were matched.
 */
@Getter
public class FileComparisonResult {

	private final String sourceFileName;

	private final String targetFileName;

	private final List<CellDifference> differences;

	private final List<String> notes;

	private final String pairingNote;

	private final boolean detailsTruncated;

	public FileComparisonResult(String sourceFileName, String targetFileName, List<CellDifference> differences,
			List<String> notes, boolean detailsTruncated) {
		this(sourceFileName, targetFileName, differences, notes, null, detailsTruncated);
	}

	public FileComparisonResult(String sourceFileName, String targetFileName, List<CellDifference> differences,
			List<String> notes, String pairingNote, boolean detailsTruncated) {
		this.sourceFileName = sourceFileName;
		this.targetFileName = targetFileName;
		this.differences = List.copyOf(differences);
		this.notes = List.copyOf(notes);
		this.pairingNote = pairingNote;
		this.detailsTruncated = detailsTruncated;
	}

	public CompareStatus getStatus() {
		return differences.isEmpty() && notes.isEmpty() ? CompareStatus.MATCH : CompareStatus.MISMATCH;
	}

	public boolean isMatch() {
		return getStatus() == CompareStatus.MATCH;
	}

	public int getDifferenceCount() {
		return differences.size();
	}

	/**
	 * Number of rows that contain at least one differing cell. All differences of one row are counted once, so a row
	 * with three changed cells still counts as one row difference.
	 * @return the number of rows with at least one cell difference
	 */
	public int getRowDifferenceCount() {
		return (int) this.differences.stream()
			.map(difference -> difference.getSheetName() + '#' + difference.getRowNumber())
			.distinct()
			.count();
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
		if (this.differences.isEmpty()) {
			return "Workbook structure differs";
		}
		String summary = this.differences.size() + (this.differences.size() == 1 ? " cell differs" : " cells differ");
		return this.detailsTruncated ? summary + " (first " + this.differences.size() + " shown)" : summary;
	}

}
