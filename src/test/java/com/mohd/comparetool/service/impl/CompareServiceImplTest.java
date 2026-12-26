package com.mohd.comparetool.service.impl;

import com.mohd.comparetool.model.CellDifference;
import com.mohd.comparetool.model.CompareStatus;
import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareProgressListener;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompareServiceImplTest {

	private final CompareServiceImpl compareService = new CompareServiceImpl();

	@TempDir
	Path sourceFolder;

	@TempDir
	Path targetFolder;

	@Test
	void compareFoldersReportsMatchWhenWorkbooksAreIdentical() throws IOException {
		writeWorkbook(this.sourceFolder, "sales.xlsx", "Sheet1",
				new Object[][] { { "Region", "Amount" }, { "North", 120.5 } });
		writeWorkbook(this.targetFolder, "sales.xlsx", "Sheet1",
				new Object[][] { { "Region", "Amount" }, { "North", 120.5 } });

		FolderComparisonResult result = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());

		assertThat(result.getTotalFiles()).isEqualTo(1);
		assertThat(result.getMatchCount()).isEqualTo(1);
		assertThat(result.getMismatchCount()).isZero();
		assertThat(result.isAllMatched()).isTrue();

		FileComparisonResult file = result.getFiles().get(0);
		assertThat(file.getSourceFileName()).isEqualTo("sales.xlsx");
		assertThat(file.getTargetFileName()).isEqualTo("sales.xlsx");
		assertThat(file.getStatus()).isEqualTo(CompareStatus.MATCH);
		assertThat(file.getDifferences()).isEmpty();
		assertThat(file.getSummary()).isEqualTo("Identical content");
	}

	@Test
	void compareFoldersReportsEveryDifferingCellOfARow() throws IOException {
		writeWorkbook(this.sourceFolder, "sales.xlsx", "Data",
				new Object[][] { { "Region", "Amount", "Owner" }, { "North", 120.5, "Alice" } });
		writeWorkbook(this.targetFolder, "sales.xlsx", "Data",
				new Object[][] { { "Region", "Amount", "Owner" }, { "South", 99.0, "Alice" } });

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getStatus()).isEqualTo(CompareStatus.MISMATCH);
		assertThat(file.getDifferenceCount()).isEqualTo(2);
		assertThat(file.getRowDifferenceCount()).isEqualTo(1);
		assertThat(file.isDetailsTruncated()).isFalse();

		List<CellDifference> differences = file.getDifferences();
		CellDifference region = differences.get(0);
		assertThat(region.getSheetName()).isEqualTo("Data");
		assertThat(region.getRowNumber()).isEqualTo(2);
		assertThat(region.getColumn()).isEqualTo("A");
		assertThat(region.getSourceValue()).isEqualTo("North");
		assertThat(region.getTargetValue()).isEqualTo("South");

		CellDifference amount = differences.get(1);
		assertThat(amount.getRowNumber()).isEqualTo(2);
		assertThat(amount.getColumn()).isEqualTo("B");
		assertThat(amount.getSourceValue()).isEqualTo("120.5");
		assertThat(amount.getTargetValue()).isEqualTo("99");

		assertThat(file.getSummary()).isEqualTo("2 cells differ");
	}

	@Test
	void compareFoldersCountsDifferingRowsSeparatelyFromCells() throws IOException {
		writeWorkbook(this.sourceFolder, "orders.xlsx", "Data",
				new Object[][] { { "A", "B" }, { "x", "y" }, { "z", "w" }, { "same", "same" } });
		writeWorkbook(this.targetFolder, "orders.xlsx", "Data",
				new Object[][] { { "A", "B" }, { "x", "changed" }, { "changed", "w" }, { "same", "same" } });

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getDifferenceCount()).isEqualTo(2);
		assertThat(file.getRowDifferenceCount()).isEqualTo(2);
	}

	@Test
	void compareFoldersDetectsRowsThatOnlyExistInOneWorkbook() throws IOException {
		writeWorkbook(this.sourceFolder, "sales.xlsx", "Data", new Object[][] { { "Region" }, { "North" } });
		writeWorkbook(this.targetFolder, "sales.xlsx", "Data",
				new Object[][] { { "Region" }, { "North" }, { "Extra" } });

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getStatus()).isEqualTo(CompareStatus.MISMATCH);
		assertThat(file.getDifferences()).hasSize(1);
		CellDifference difference = file.getDifferences().get(0);
		assertThat(difference.getRowNumber()).isEqualTo(3);
		assertThat(difference.getColumn()).isEqualTo("A");
		assertThat(difference.getSourceValue()).isEmpty();
		assertThat(difference.getTargetValue()).isEqualTo("Extra");
	}

	@Test
	void compareFoldersMarksFilesThatOnlyExistInOneFolderAsMismatch() throws IOException {
		writeWorkbook(this.sourceFolder, "only-source.xlsx", "Sheet1", new Object[][] { { "value" } });
		writeWorkbook(this.targetFolder, "only-target.xlsx", "Sheet1", new Object[][] { { "value" } });

		FolderComparisonResult result = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());

		assertThat(result.getFiles()).hasSize(2);
		assertThat(result.getMatchCount()).isZero();
		assertThat(result.getMismatchCount()).isEqualTo(2);

		FileComparisonResult sourceOnly = result.getFiles().get(0);
		assertThat(sourceOnly.getSourceFileName()).isEqualTo("only-source.xlsx");
		assertThat(sourceOnly.getTargetFileName()).isNull();
		assertThat(sourceOnly.getStatus()).isEqualTo(CompareStatus.MISMATCH);
		assertThat(sourceOnly.getNotes()).containsExactly("File is missing in the target folder");

		FileComparisonResult targetOnly = result.getFiles().get(1);
		assertThat(targetOnly.getSourceFileName()).isNull();
		assertThat(targetOnly.getTargetFileName()).isEqualTo("only-target.xlsx");
		assertThat(targetOnly.getNotes()).containsExactly("File is missing in the source folder");
	}

	@Test
	void compareFoldersPairsFilesWhoseNamesDifferOnlyByNumbers() throws IOException {
		writeWorkbook(this.sourceFolder, "customer.xlsx", "Data", new Object[][] { { "Name" }, { "Alice" } });
		writeWorkbook(this.targetFolder, "customer_99293_0.xlsx", "Data",
				new Object[][] { { "Name" }, { "Alice" } });

		FolderComparisonResult result = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());

		assertThat(result.getFiles()).hasSize(1);
		FileComparisonResult file = result.getFiles().get(0);
		assertThat(file.getSourceFileName()).isEqualTo("customer.xlsx");
		assertThat(file.getTargetFileName()).isEqualTo("customer_99293_0.xlsx");
		assertThat(file.getStatus()).isEqualTo(CompareStatus.MATCH);
		assertThat(file.getPairingNote()).isEqualTo(
				"Files were paired by name ignoring numbers: 'customer.xlsx' with 'customer_99293_0.xlsx'");
	}

	@Test
	void compareFoldersComparesDifferentlyNamedPairsCellByCell() throws IOException {
		writeWorkbook(this.sourceFolder, "customer.xlsx", "Data", new Object[][] { { "Name" }, { "Alice" } });
		writeWorkbook(this.targetFolder, "Customer-2024_0001.xlsx", "Data", new Object[][] { { "Name" }, { "Bob" } });

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getStatus()).isEqualTo(CompareStatus.MISMATCH);
		assertThat(file.getDifferenceCount()).isEqualTo(1);
		assertThat(file.getDifferences().get(0).getRowNumber()).isEqualTo(2);
		assertThat(file.getDifferences().get(0).getColumn()).isEqualTo("A");
		assertThat(file.getDifferences().get(0).getSourceValue()).isEqualTo("Alice");
		assertThat(file.getDifferences().get(0).getTargetValue()).isEqualTo("Bob");
		assertThat(file.getPairingNote()).contains("ignoring numbers");
	}

	@Test
	void compareFoldersPairsFilesWithTheSameKeyInAlphabeticalOrder() throws IOException {
		writeWorkbook(this.sourceFolder, "report.xlsx", "Data", new Object[][] { { "first" } });
		writeWorkbook(this.sourceFolder, "report_2.xlsx", "Data", new Object[][] { { "second" } });
		writeWorkbook(this.targetFolder, "report_1.xlsx", "Data", new Object[][] { { "first" } });

		FolderComparisonResult result = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());

		assertThat(result.getFiles()).hasSize(2);

		FileComparisonResult paired = result.getFiles().get(0);
		assertThat(paired.getSourceFileName()).isEqualTo("report.xlsx");
		assertThat(paired.getTargetFileName()).isEqualTo("report_1.xlsx");
		assertThat(paired.getStatus()).isEqualTo(CompareStatus.MATCH);

		FileComparisonResult unpaired = result.getFiles().get(1);
		assertThat(unpaired.getSourceFileName()).isEqualTo("report_2.xlsx");
		assertThat(unpaired.getTargetFileName()).isNull();
		assertThat(unpaired.getNotes()).containsExactly("File is missing in the target folder");
	}

	@Test
	void compareFileRecomparesASinglePairAfterTheWorkbookChanged() throws IOException {
		writeWorkbook(this.sourceFolder, "customer.xlsx", "Data", new Object[][] { { "Name" }, { "Alice" } });
		writeWorkbook(this.targetFolder, "customer_100003_002.xlsx", "Data",
				new Object[][] { { "Name" }, { "Bob" } });

		FolderComparisonResult first = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());
		assertThat(first.getFiles().get(0).getStatus()).isEqualTo(CompareStatus.MISMATCH);

		writeWorkbook(this.targetFolder, "customer_100003_002.xlsx", "Data",
				new Object[][] { { "Name" }, { "Alice" } });

		FileComparisonResult refreshed = this.compareService.compareFile(this.sourceFolder.toString(),
				this.targetFolder.toString(), "customer.xlsx", "customer_100003_002.xlsx");

		assertThat(refreshed.getStatus()).isEqualTo(CompareStatus.MATCH);
		assertThat(refreshed.getDifferences()).isEmpty();
		assertThat(refreshed.getSourceFileName()).isEqualTo("customer.xlsx");
		assertThat(refreshed.getTargetFileName()).isEqualTo("customer_100003_002.xlsx");
	}

	@Test
	void compareFilePicksUpAWorkbookThatWasAddedAfterTheLastComparison() throws IOException {
		writeWorkbook(this.sourceFolder, "orders.xlsx", "Data", new Object[][] { { "Item" } });

		FolderComparisonResult first = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());
		assertThat(first.getFiles().get(0).getTargetFileName()).isNull();
		assertThat(first.getFiles().get(0).getStatus()).isEqualTo(CompareStatus.MISMATCH);

		writeWorkbook(this.targetFolder, "orders_2026.xlsx", "Data", new Object[][] { { "Item" } });

		FileComparisonResult refreshed = this.compareService.compareFile(this.sourceFolder.toString(),
				this.targetFolder.toString(), "orders.xlsx", null);

		assertThat(refreshed.getTargetFileName()).isEqualTo("orders_2026.xlsx");
		assertThat(refreshed.getStatus()).isEqualTo(CompareStatus.MATCH);
	}

	@Test
	void compareFileFailsWhenTheWorkbookNoLongerExists() {
		assertThatThrownBy(() -> this.compareService.compareFile(this.sourceFolder.toString(),
				this.targetFolder.toString(), "ghost.xlsx", "ghost.xlsx"))
			.isInstanceOf(CompareException.class)
			.hasMessageContaining("was not found in the source or the target folder");
	}

	@Test
	void compareFoldersIgnoresNonExcelFilesAndExcelLockFiles() throws IOException {
		Files.writeString(this.sourceFolder.resolve("notes.txt"), "not a workbook");
		Files.writeString(this.targetFolder.resolve("notes.txt"), "not a workbook");
		Files.writeString(this.sourceFolder.resolve("~$sales.xlsx"), "lock file");

		FolderComparisonResult result = this.compareService.compareFolders(this.sourceFolder.toString(),
				this.targetFolder.toString());

		assertThat(result.getFiles()).isEmpty();
		assertThat(result.getTotalFiles()).isZero();
	}

	@Test
	void compareFoldersDetectsSheetsThatOnlyExistInOneWorkbook() throws IOException {
		writeWorkbook(this.sourceFolder, "sales.xlsx",
				List.of(Map.entry("Summary", new Object[][] { { "value" } }),
						Map.entry("Details", new Object[][] { { "value" } })));
		writeWorkbook(this.targetFolder, "sales.xlsx",
				List.of(Map.entry("Summary", new Object[][] { { "value" } })));

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getStatus()).isEqualTo(CompareStatus.MISMATCH);
		assertThat(file.getDifferences()).isEmpty();
		assertThat(file.getNotes()).containsExactly("Sheet 'Details' is missing in the target workbook");
		assertThat(file.getSummary()).isEqualTo("Workbook structure differs");
	}

	@Test
	void compareFoldersReportsDifferentSheetNames() throws IOException {
		writeWorkbook(this.sourceFolder, "sales.xlsx", "Source Sheet", new Object[][] { { "value" } });
		writeWorkbook(this.targetFolder, "sales.xlsx", "Target Sheet", new Object[][] { { "value" } });

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getStatus()).isEqualTo(CompareStatus.MISMATCH);
		assertThat(file.getNotes()).containsExactly(
				"Sheet #1 is named 'Source Sheet' in the source and 'Target Sheet' in the target");
	}

	@Test
	void compareFoldersLimitsTheStoredDifferencesPerSheet() throws IOException {
		int rowCount = CompareServiceImpl.MAX_DIFFERENCES_PER_SHEET + 50;
		Object[][] sourceRows = new Object[rowCount][1];
		Object[][] targetRows = new Object[rowCount][1];
		for (int rowIndex = 0; rowIndex < rowCount; rowIndex++) {
			sourceRows[rowIndex][0] = "source-" + rowIndex;
			targetRows[rowIndex][0] = "target-" + rowIndex;
		}
		writeWorkbook(this.sourceFolder, "sales.xlsx", "Data", sourceRows);
		writeWorkbook(this.targetFolder, "sales.xlsx", "Data", targetRows);

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.isDetailsTruncated()).isTrue();
		assertThat(file.getDifferenceCount()).isEqualTo(rowCount);
		assertThat(file.getRowDifferenceCount()).isEqualTo(rowCount);
		assertThat(file.getDifferences()).hasSize(CompareServiceImpl.MAX_DIFFERENCES_PER_SHEET);
	}

	@Test
	void compareFoldersComparesEverySheetEvenWhenTheFirstSheetExceedsTheStoredDifferenceLimit() throws IOException {
		int firstSheetRows = CompareServiceImpl.MAX_DIFFERENCES_PER_SHEET + 20;
		Object[][] sourceFirst = new Object[firstSheetRows][1];
		Object[][] targetFirst = new Object[firstSheetRows][1];
		for (int rowIndex = 0; rowIndex < firstSheetRows; rowIndex++) {
			sourceFirst[rowIndex][0] = "source-" + rowIndex;
			targetFirst[rowIndex][0] = "target-" + rowIndex;
		}
		writeWorkbook(this.sourceFolder, "report.xlsx", List.of(Map.entry("First", sourceFirst),
				Map.entry("Second", new Object[][] { { "Status" }, { "changed" } })));
		writeWorkbook(this.targetFolder, "report.xlsx", List.of(Map.entry("First", targetFirst),
				Map.entry("Second", new Object[][] { { "Status" }, { "original" } })));

		FileComparisonResult file = this.compareService
			.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString())
			.getFiles()
			.get(0);

		assertThat(file.getDifferenceCount()).isEqualTo(firstSheetRows + 1);
		assertThat(file.getRowDifferenceCount()).isEqualTo(firstSheetRows + 1);
		assertThat(file.isDetailsTruncated()).isTrue();
		assertThat(file.getDifferences()).hasSize(CompareServiceImpl.MAX_DIFFERENCES_PER_SHEET + 1);
		assertThat(file.getDifferences()).anyMatch(difference -> "Second".equals(difference.getSheetName()));
		assertThat(file.getSummary()).isEqualTo((firstSheetRows + 1) + " cells differ ("
				+ (CompareServiceImpl.MAX_DIFFERENCES_PER_SHEET + 1) + " shown)");
	}

	@Test
	void compareFoldersDoesNotModifyTheComparedWorkbooks() throws IOException {
		Path source = writeWorkbook(this.sourceFolder, "sales.xlsx", "Data",
				new Object[][] { { "Region", "Amount" }, { "North", 120.5 } });
		Path target = writeWorkbook(this.targetFolder, "sales.xlsx", "Data",
				new Object[][] { { "Region", "Amount" }, { "South", 99.0 } });
		byte[] sourceBefore = Files.readAllBytes(source);
		byte[] targetBefore = Files.readAllBytes(target);

		this.compareService.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString());

		assertThat(Files.readAllBytes(source)).isEqualTo(sourceBefore);
		assertThat(Files.readAllBytes(target)).isEqualTo(targetBefore);
	}

	@Test
	void compareFoldersFailsWhenSourceFolderDoesNotExist() {
		String missingFolder = this.sourceFolder.resolve("missing").toString();

		assertThatThrownBy(() -> this.compareService.compareFolders(missingFolder, this.targetFolder.toString()))
			.isInstanceOf(CompareException.class)
			.hasMessageContaining("Source folder does not exist or is not a directory");
	}

	@Test
	void compareFoldersFailsWhenTargetFolderIsBlank() {
		assertThatThrownBy(() -> this.compareService.compareFolders(this.sourceFolder.toString(), " "))
			.isInstanceOf(CompareException.class)
			.hasMessageContaining("Target folder is required");
	}

	@Test
	void compareFoldersReportsEveryComparedFileToTheProgressListener() throws IOException {
		writeWorkbook(this.sourceFolder, "customer.xlsx", "Data", new Object[][] { { "Name" } });
		writeWorkbook(this.targetFolder, "customer_77.xlsx", "Data", new Object[][] { { "Name" } });
		writeWorkbook(this.sourceFolder, "orders.xlsx", "Data", new Object[][] { { "Item" } });
		writeWorkbook(this.targetFolder, "orders.xlsx", "Data", new Object[][] { { "Item" } });

		ProgressRecorder recorder = new ProgressRecorder();
		this.compareService.compareFolders(this.sourceFolder.toString(), this.targetFolder.toString(), recorder);

		assertThat(recorder.discovered).containsExactly(2);
		assertThat(recorder.started).containsExactly("customer.xlsx \u2192 customer_77.xlsx|0/2", "orders.xlsx|1/2");
	}

	@Test
	void compareFileReportsTheSelectedFileToTheProgressListener() throws IOException {
		writeWorkbook(this.sourceFolder, "customer.xlsx", "Data", new Object[][] { { "Name" } });
		writeWorkbook(this.targetFolder, "customer.xlsx", "Data", new Object[][] { { "Name" } });

		ProgressRecorder recorder = new ProgressRecorder();
		this.compareService.compareFile(this.sourceFolder.toString(), this.targetFolder.toString(), "customer.xlsx",
				"customer.xlsx", recorder);

		assertThat(recorder.discovered).containsExactly(1);
		assertThat(recorder.started).containsExactly("customer.xlsx|0/1");
	}

	/**
	 * Collects the progress updates of the comparison service.
	 */
	private static final class ProgressRecorder implements CompareProgressListener {

		private final List<Integer> discovered = new ArrayList<>();

		private final List<String> started = new ArrayList<>();

		@Override
		public void onFilesDiscovered(int totalFiles) {
			this.discovered.add(totalFiles);
		}

		@Override
		public void onFileStarted(String fileLabel, int completedFiles, int totalFiles) {
			this.started.add(fileLabel + "|" + completedFiles + "/" + totalFiles);
		}

	}

	private Path writeWorkbook(Path folder, String fileName, String sheetName, Object[][] values) throws IOException {
		return writeWorkbook(folder, fileName, List.of(Map.entry(sheetName, values)));
	}

	private Path writeWorkbook(Path folder, String fileName, List<Map.Entry<String, Object[][]>> sheets)
			throws IOException {
		Path file = folder.resolve(fileName);
		try (Workbook workbook = new XSSFWorkbook(); OutputStream outputStream = Files.newOutputStream(file)) {
			for (Map.Entry<String, Object[][]> sheetEntry : sheets) {
				Sheet sheet = workbook.createSheet(sheetEntry.getKey());
				Object[][] values = sheetEntry.getValue();
				for (int rowIndex = 0; rowIndex < values.length; rowIndex++) {
					Row row = sheet.createRow(rowIndex);
					for (int columnIndex = 0; columnIndex < values[rowIndex].length; columnIndex++) {
						writeCell(row, columnIndex, values[rowIndex][columnIndex]);
					}
				}
			}
			workbook.write(outputStream);
		}
		return file;
	}

	private void writeCell(Row row, int columnIndex, Object value) {
		switch (value) {
			case null -> {
			}
			case Number number -> row.createCell(columnIndex).setCellValue(number.doubleValue());
			case Boolean bool -> row.createCell(columnIndex).setCellValue(bool);
			default -> row.createCell(columnIndex).setCellValue(value.toString());
		}
	}



}
