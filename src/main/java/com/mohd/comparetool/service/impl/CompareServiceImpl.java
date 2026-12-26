package com.mohd.comparetool.service.impl;

import com.mohd.comparetool.model.CellDifference;
import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareProgressListener;
import com.mohd.comparetool.service.CompareService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Default {@link CompareService} implementation based on Apache POI.
 * <p>
 * Files are paired by their name <strong>ignoring numbers</strong>: {@code customer.xlsx} is compared with
 * {@code customer_99293_0.xlsx}, because both reduce to the same alphabetical key {@code customer}. Files that share a
 * key are paired in alphabetical order. For every pair the service walks the sheets from the first to the last sheet,
 * then every row and finally every cell of that row, so a file is compared completely cell by cell instead of stopping
 * at the first mismatch.
 */
@Service
public class CompareServiceImpl implements CompareService {

	/**
	 * Upper bound of cell differences that are stored per sheet, so a completely different workbook does not produce an
	 * endless details page. The comparison itself always walks every sheet, every row and every cell; only the stored
	 * details are limited.
	 */
	static final int MAX_DIFFERENCES_PER_SHEET = 250;

	/**
	 * Excel extensions supported by {@link WorkbookFactory}.
	 */
	private static final Set<String> EXCEL_EXTENSIONS = Set.of("xls", "xlsx", "xlsm");

	private static final Pattern DIGITS = Pattern.compile("\\d+");

	private static final Pattern SEPARATORS = Pattern.compile("[_\\-.\\s]+");

	private static final Pattern EDGE_SEPARATORS = Pattern.compile("^_+|_+$");

	private static final Logger log = LoggerFactory.getLogger(CompareServiceImpl.class);

	@Override
	public FolderComparisonResult compareFolders(String sourceFolder, String targetFolder,
			CompareProgressListener listener) {
		Path sourceDirectory = toDirectory(sourceFolder, "Source");
		Path targetDirectory = toDirectory(targetFolder, "Target");

		Map<String, List<Path>> sourceFiles = groupExcelFiles(sourceDirectory);
		Map<String, List<Path>> targetFiles = groupExcelFiles(targetDirectory);

		Set<String> fileKeys = new TreeSet<>();
		fileKeys.addAll(sourceFiles.keySet());
		fileKeys.addAll(targetFiles.keySet());

		int totalFiles = countFiles(fileKeys, sourceFiles, targetFiles);
		listener.onFilesDiscovered(totalFiles);

		List<FileComparisonResult> results = new ArrayList<>();
		int completedFiles = 0;
		for (String fileKey : fileKeys) {
			List<Path> sources = sourceFiles.getOrDefault(fileKey, List.of());
			List<Path> targets = targetFiles.getOrDefault(fileKey, List.of());
			int pairedFiles = Math.min(sources.size(), targets.size());
			for (int fileIndex = 0; fileIndex < pairedFiles; fileIndex++) {
				Path source = sources.get(fileIndex);
				Path target = targets.get(fileIndex);
				listener.onFileStarted(comparisonLabel(source, target), completedFiles, totalFiles);
				results.add(compareFiles(source, target));
				completedFiles++;
			}
			for (int fileIndex = pairedFiles; fileIndex < sources.size(); fileIndex++) {
				Path source = sources.get(fileIndex);
				listener.onFileStarted(fileName(source), completedFiles, totalFiles);
				results.add(new FileComparisonResult(fileName(source), null, List.of(),
						List.of("File is missing in the target folder"), false));
				completedFiles++;
			}
			for (int fileIndex = pairedFiles; fileIndex < targets.size(); fileIndex++) {
				Path target = targets.get(fileIndex);
				listener.onFileStarted(fileName(target), completedFiles, totalFiles);
				results.add(new FileComparisonResult(null, fileName(target), List.of(),
						List.of("File is missing in the source folder"), false));
				completedFiles++;
			}
		}
		return new FolderComparisonResult(sourceDirectory.toString(), targetDirectory.toString(), LocalDateTime.now(),
				results);
	}

	@Override
	public FileComparisonResult compareFile(String sourceFolder, String targetFolder, String sourceFileName,
			String targetFileName, CompareProgressListener listener) {
		Path sourceDirectory = toDirectory(sourceFolder, "Source");
		Path targetDirectory = toDirectory(targetFolder, "Target");
		String referenceName = (sourceFileName != null) ? sourceFileName : targetFileName;
		if (referenceName == null || referenceName.isBlank()) {
			throw new CompareException("No file was selected for the comparison");
		}
		String fileKey = comparisonKey(referenceName);
		Path sourceFile = findFile(sourceDirectory, fileKey, sourceFileName);
		Path targetFile = findFile(targetDirectory, fileKey, targetFileName);
		listener.onFilesDiscovered(1);
		listener.onFileStarted(singleComparisonLabel(sourceFile, targetFile, referenceName), 0, 1);
		if (sourceFile != null && targetFile != null) {
			return compareFiles(sourceFile, targetFile);
		}
		if (sourceFile != null) {
			return new FileComparisonResult(fileName(sourceFile), null, List.of(),
					List.of("File is missing in the target folder"), false);
		}
		if (targetFile != null) {
			return new FileComparisonResult(null, fileName(targetFile), List.of(),
					List.of("File is missing in the source folder"), false);
		}
		throw new CompareException("'" + referenceName + "' was not found in the source or the target folder");
	}

	/**
	 * Counts the file pairs that will be compared, so the progress bar can show a percentage.
	 */
	private int countFiles(Set<String> fileKeys, Map<String, List<Path>> sourceFiles,
			Map<String, List<Path>> targetFiles) {
		int totalFiles = 0;
		for (String fileKey : fileKeys) {
			totalFiles += Math.max(sourceFiles.getOrDefault(fileKey, List.of()).size(),
					targetFiles.getOrDefault(fileKey, List.of()).size());
		}
		return totalFiles;
	}

	/**
	 * Builds the name that is shown while a pair is compared. A pair whose two names differ shows both names, because
	 * files are paired by name ignoring numbers.
	 */
	private String comparisonLabel(Path sourceFile, Path targetFile) {
		String sourceName = fileName(sourceFile);
		String targetName = fileName(targetFile);
		return sourceName.equalsIgnoreCase(targetName) ? sourceName : sourceName + " \u2192 " + targetName;
	}

	private String singleComparisonLabel(Path sourceFile, Path targetFile, String referenceName) {
		if (sourceFile != null && targetFile != null) {
			return comparisonLabel(sourceFile, targetFile);
		}
		if (sourceFile != null) {
			return fileName(sourceFile);
		}
		return (targetFile != null) ? fileName(targetFile) : referenceName;
	}

	/**
	 * Finds the file of a folder that belongs to a comparison key. The preferred name wins, otherwise the first file
	 * of the group is used, so renamed or newly added workbooks are picked up by a re-comparison.
	 */
	private Path findFile(Path directory, String fileKey, String preferredFileName) {
		List<Path> candidates = groupExcelFiles(directory).getOrDefault(fileKey, List.of());
		if (candidates.isEmpty()) {
			return null;
		}
		if (preferredFileName != null) {
			for (Path candidate : candidates) {
				if (fileName(candidate).equalsIgnoreCase(preferredFileName)) {
					return candidate;
				}
			}
		}
		return candidates.getFirst();
	}

	/**
	 * Compares two workbooks cell by cell and collects every difference of every row.
	 * @param sourceFile the workbook of the source folder
	 * @param targetFile the workbook of the target folder
	 * @return the outcome of the comparison
	 */
	FileComparisonResult compareFiles(Path sourceFile, Path targetFile) {
		List<String> notes = new ArrayList<>();
		DifferenceCollector collector = new DifferenceCollector();
		String sourceName = fileName(sourceFile);
		String targetName = fileName(targetFile);
		String pairingNote = (sourceName.equalsIgnoreCase(targetName)) ? null
				: "Files were paired by name ignoring numbers: '" + sourceName + "' with '" + targetName + "'";
		try (Workbook sourceWorkbook = openWorkbook(sourceFile);
				Workbook targetWorkbook = openWorkbook(targetFile)) {
			DataFormatter formatter = new DataFormatter(Locale.US);
			FormulaEvaluator sourceEvaluator = sourceWorkbook.getCreationHelper().createFormulaEvaluator();
			FormulaEvaluator targetEvaluator = targetWorkbook.getCreationHelper().createFormulaEvaluator();
			int sheetCount = Math.max(sourceWorkbook.getNumberOfSheets(), targetWorkbook.getNumberOfSheets());
			for (int sheetIndex = 0; sheetIndex < sheetCount; sheetIndex++) {
				Sheet sourceSheet = sheet(sourceWorkbook, sheetIndex);
				Sheet targetSheet = sheet(targetWorkbook, sheetIndex);
				if (sourceSheet == null) {
					notes.add("Sheet '" + targetSheet.getSheetName() + "' is missing in the source workbook");
					continue;
				}
				if (targetSheet == null) {
					notes.add("Sheet '" + sourceSheet.getSheetName() + "' is missing in the target workbook");
					continue;
				}
				if (!sourceSheet.getSheetName().equals(targetSheet.getSheetName())) {
					notes.add("Sheet #" + (sheetIndex + 1) + " is named '" + sourceSheet.getSheetName()
							+ "' in the source and '" + targetSheet.getSheetName() + "' in the target");
				}
				compareSheets(sourceSheet, targetSheet, formatter, sourceEvaluator, targetEvaluator, collector);
			}
		}
		catch (IOException | RuntimeException ex) {
			log.warn("Could not compare '{}' with '{}'", sourceFile, targetFile, ex);
			notes.add("File could not be read: " + ex.getMessage());
		}
		return new FileComparisonResult(sourceName, targetName, collector.differences(), notes, pairingNote,
				collector.isTruncated(), collector.getDifferenceCount(), collector.getRowDifferenceCount());
	}

	/**
	 * Compares all rows of two sheets. Row {@code n} of the source is compared with row {@code n} of the target and
	 * every cell of the row is checked, including cells that only exist on one side. The comparison never stops early,
	 * so every sheet is inspected completely even when one sheet already produced a lot of differences.
	 */
	private void compareSheets(Sheet sourceSheet, Sheet targetSheet, DataFormatter formatter,
			FormulaEvaluator sourceEvaluator, FormulaEvaluator targetEvaluator, DifferenceCollector collector) {
		int lastRowIndex = Math.max(sourceSheet.getLastRowNum(), targetSheet.getLastRowNum());
		for (int rowIndex = 0; rowIndex <= lastRowIndex; rowIndex++) {
			Row sourceRow = sourceSheet.getRow(rowIndex);
			Row targetRow = targetSheet.getRow(rowIndex);
			if (sourceRow == null && targetRow == null) {
				continue;
			}
			int lastCellIndex = Math.max(lastCellIndex(sourceRow), lastCellIndex(targetRow));
			for (int cellIndex = 0; cellIndex < lastCellIndex; cellIndex++) {
				String sourceValue = cellValue(sourceRow, cellIndex, formatter, sourceEvaluator);
				String targetValue = cellValue(targetRow, cellIndex, formatter, targetEvaluator);
				if (!sourceValue.equals(targetValue)) {
					collector.add(new CellDifference(sourceSheet.getSheetName(), rowIndex + 1,
							CellReference.convertNumToColString(cellIndex), sourceValue, targetValue));
				}
			}
		}
	}

	/**
	 * Reads the displayed value of a cell, so formatted numbers and dates are compared the way Excel shows them.
	 * Blank or missing cells result in an empty string.
	 */
	private String cellValue(Row row, int cellIndex, DataFormatter formatter, FormulaEvaluator evaluator) {
		if (row == null) {
			return "";
		}
		Cell cell = row.getCell(cellIndex, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
		if (cell == null) {
			return "";
		}
		String value;
		try {
			value = formatter.formatCellValue(cell, evaluator);
		}
		catch (RuntimeException ex) {
			// A formula that cannot be evaluated is compared by its raw representation instead.
			value = formatter.formatCellValue(cell);
		}
		return (value == null) ? "" : value.strip();
	}

	private int lastCellIndex(Row row) {
		if (row == null || row.getLastCellNum() < 0) {
			return 0;
		}
		return row.getLastCellNum();
	}

	/**
	 * Opens a workbook <strong>read-only</strong>: a comparison must never modify (or "repair") the files on disk.
	 */
	private Workbook openWorkbook(Path file) throws IOException {
		return WorkbookFactory.create(file.toFile(), null, true);
	}

	private Sheet sheet(Workbook workbook, int sheetIndex) {
		return (sheetIndex < workbook.getNumberOfSheets()) ? workbook.getSheetAt(sheetIndex) : null;
	}

	private String fileName(Path file) {
		return (file != null) ? file.getFileName().toString() : null;
	}

	private Path toDirectory(String folder, String label) {
		if (folder == null || folder.isBlank()) {
			throw new CompareException(label + " folder is required");
		}
		Path directory;
		try {
			directory = Path.of(folder.strip());
		}
		catch (InvalidPathException ex) {
			throw new CompareException(label + " folder is not a valid path: " + folder, ex);
		}
		if (!Files.isDirectory(directory)) {
			throw new CompareException(label + " folder does not exist or is not a directory: " + folder.strip());
		}
		return directory.toAbsolutePath().normalize();
	}

	private Map<String, List<Path>> groupExcelFiles(Path directory) {
		try (Stream<Path> files = Files.list(directory)) {
			return files.filter(Files::isRegularFile)
				.filter(this::isExcelFile)
				.sorted(Comparator.comparing(this::fileName, String.CASE_INSENSITIVE_ORDER))
				.collect(Collectors.groupingBy(file -> comparisonKey(fileName(file)), TreeMap::new,
						Collectors.toList()));
		}
		catch (IOException ex) {
			throw new CompareException("Unable to read the content of folder: " + directory, ex);
		}
	}

	/**
	 * Builds the key that is used to pair files of both folders. Numbers, the file extension and separator variants are
	 * removed, so {@code customer.xlsx} and {@code customer_99293_0.xlsx} share the key {@code customer}.
	 * @param fileName name of the workbook including its extension
	 * @return the alphabetical comparison key of the file
	 */
	private String comparisonKey(String fileName) {
		String baseName = fileName;
		int extensionSeparator = baseName.lastIndexOf('.');
		if (extensionSeparator > -1) {
			baseName = baseName.substring(0, extensionSeparator);
		}
		String lowerCaseName = baseName.toLowerCase(Locale.ROOT);
		String withoutDigits = DIGITS.matcher(lowerCaseName).replaceAll("");
		String withoutSeparators = SEPARATORS.matcher(withoutDigits).replaceAll("_");
		String key = EDGE_SEPARATORS.matcher(withoutSeparators).replaceAll("");
		return key.isBlank() ? lowerCaseName : key;
	}

	private boolean isExcelFile(Path file) {
		String name = file.getFileName().toString();
		if (name.startsWith("~$")) {
			// Excel lock file that is created while a workbook is open.
			return false;
		}
		int extensionSeparator = name.lastIndexOf('.');
		return extensionSeparator > -1
				&& EXCEL_EXTENSIONS.contains(name.substring(extensionSeparator + 1).toLowerCase(Locale.ROOT));
	}

	/**
	 * Counts every cell difference of every sheet and stores at most {@link #MAX_DIFFERENCES_PER_SHEET} of them per
	 * sheet. Because the comparison is never aborted, the totals cover all sheets and every sheet with differences is
	 * represented in the details list.
	 */
	private static final class DifferenceCollector {

		private final List<CellDifference> differences = new ArrayList<>();

		private final Map<String, Integer> storedPerSheet = new HashMap<>();

		private final Set<String> differentRows = new HashSet<>();

		private int differenceCount;

		private boolean truncated;

		private void add(CellDifference difference) {
			this.differenceCount++;
			this.differentRows.add(difference.getSheetName() + '#' + difference.getRowNumber());
			int stored = this.storedPerSheet.getOrDefault(difference.getSheetName(), 0);
			if (stored >= MAX_DIFFERENCES_PER_SHEET) {
				this.truncated = true;
				return;
			}
			this.differences.add(difference);
			this.storedPerSheet.put(difference.getSheetName(), stored + 1);
		}

		private List<CellDifference> differences() {
			return this.differences;
		}

		private int getDifferenceCount() {
			return this.differenceCount;
		}

		private int getRowDifferenceCount() {
			return this.differentRows.size();
		}

		private boolean isTruncated() {
			return this.truncated;
		}

	}




}
