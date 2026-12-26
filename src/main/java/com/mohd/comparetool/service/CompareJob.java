package com.mohd.comparetool.service;

import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * State of a comparison that runs in the background while the page polls its progress.
 * <p>
 * The job is filled by {@link CompareJobServiceImpl}: the progress listener stores the current file and the number of
 * compared files, the worker thread stores the result of the comparison or the error message when it failed.
 */
public class CompareJob {

	/**
	 * Kind of comparison a job performs.
	 */
	public enum Kind {
		FOLDER, FILE
	}

	private final String id;

	private final Kind kind;

	private final int fileIndex;

	private final LocalDateTime startedAt = LocalDateTime.now();

	private volatile int totalFiles;

	private volatile int completedFiles;

	private volatile String currentFileName;

	private volatile boolean finished;

	private volatile String errorMessage;

	private volatile FolderComparisonResult folderResult;

	private volatile FileComparisonResult fileResult;

	public CompareJob(String id, Kind kind, int fileIndex) {
		this.id = id;
		this.kind = kind;
		this.fileIndex = fileIndex;
	}

	public void filesDiscovered(int totalFiles) {
		this.totalFiles = totalFiles;
	}

	public void fileStarted(String fileName, int completedFiles, int totalFiles) {
		this.currentFileName = fileName;
		this.completedFiles = completedFiles;
		this.totalFiles = totalFiles;
	}

	public void completed(FolderComparisonResult result) {
		this.folderResult = result;
		this.completedFiles = result.getTotalFiles();
		this.totalFiles = result.getTotalFiles();
		this.finished = true;
	}

	public void completed(FileComparisonResult result) {
		this.fileResult = result;
		this.completedFiles = 1;
		this.totalFiles = 1;
		this.finished = true;
	}

	public void failed(String message) {
		this.errorMessage = message;
		this.finished = true;
	}

	public boolean isExpired(Duration timeToLive) {
		return this.startedAt.plus(timeToLive).isBefore(LocalDateTime.now());
	}

	public String getId() {
		return this.id;
	}

	public Kind getKind() {
		return this.kind;
	}

	public boolean isFolderComparison() {
		return this.kind == Kind.FOLDER;
	}

	public int getFileIndex() {
		return this.fileIndex;
	}

	public int getTotalFiles() {
		return this.totalFiles;
	}

	public int getCompletedFiles() {
		return this.completedFiles;
	}

	public String getCurrentFileName() {
		return this.currentFileName;
	}

	public boolean isFinished() {
		return this.finished;
	}

	public String getErrorMessage() {
		return this.errorMessage;
	}

	public FolderComparisonResult getFolderResult() {
		return this.folderResult;
	}

	public FileComparisonResult getFileResult() {
		return this.fileResult;
	}

}
