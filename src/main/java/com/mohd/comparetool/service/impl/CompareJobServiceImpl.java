package com.mohd.comparetool.service.impl;

import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareJob;
import com.mohd.comparetool.service.CompareJobService;
import com.mohd.comparetool.service.CompareProgressListener;
import com.mohd.comparetool.service.CompareService;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Default {@link CompareJobService}: every comparison runs on its own virtual thread and reports its progress through a
 * {@link CompareProgressListener}. The browser polls {@link #findJob(String)} until the job has finished; a finished job
 * is removed with {@link #discardJob(String)} as soon as the controller has taken over its result.
 */
@Service
public class CompareJobServiceImpl implements CompareJobService {

	/**
	 * How long the state of a job is kept when the browser never collects it.
	 */
	static final Duration JOB_TIME_TO_LIVE = Duration.ofMinutes(15);

	private static final Logger log = LoggerFactory.getLogger(CompareJobServiceImpl.class);

	private final CompareService compareService;

	private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

	private final Map<String, CompareJob> jobs = new ConcurrentHashMap<>();

	public CompareJobServiceImpl(CompareService compareService) {
		this.compareService = compareService;
	}

	@Override
	public String startFolderComparison(String sourceFolder, String targetFolder) {
		CompareJob job = register(CompareJob.Kind.FOLDER, -1);
		this.executor.submit(() -> runFolderComparison(job, sourceFolder, targetFolder));
		return job.getId();
	}

	@Override
	public String startFileComparison(String sourceFolder, String targetFolder, String sourceFileName,
			String targetFileName, int fileIndex) {
		CompareJob job = register(CompareJob.Kind.FILE, fileIndex);
		this.executor.submit(() -> runFileComparison(job, sourceFolder, targetFolder, sourceFileName, targetFileName));
		return job.getId();
	}

	@Override
	public Optional<CompareJob> findJob(String jobId) {
		return (jobId == null) ? Optional.empty() : Optional.ofNullable(this.jobs.get(jobId));
	}

	@Override
	public void discardJob(String jobId) {
		if (jobId != null) {
			this.jobs.remove(jobId);
		}
	}

	/**
	 * Compares both folders and stores the outcome in the job. Runtime errors (missing folders, unreadable workbooks)
	 * end the job as well, so the page never polls a job that can no longer finish.
	 */
	private void runFolderComparison(CompareJob job, String sourceFolder, String targetFolder) {
		try {
			FolderComparisonResult result = this.compareService.compareFolders(sourceFolder, targetFolder,
					listenerFor(job));
			job.completed(result);
		}
		catch (RuntimeException ex) {
			job.failed(describe(ex));
		}
	}

	/**
	 * Re-compares a single file pair and stores the outcome in the job.
	 */
	private void runFileComparison(CompareJob job, String sourceFolder, String targetFolder, String sourceFileName,
			String targetFileName) {
		try {
			FileComparisonResult result = this.compareService.compareFile(sourceFolder, targetFolder, sourceFileName,
					targetFileName, listenerFor(job));
			job.completed(result);
		}
		catch (RuntimeException ex) {
			job.failed(describe(ex));
		}
	}

	private CompareProgressListener listenerFor(CompareJob job) {
		return new CompareProgressListener() {
			@Override
			public void onFilesDiscovered(int totalFiles) {
				job.filesDiscovered(totalFiles);
			}

			@Override
			public void onFileStarted(String fileLabel, int completedFiles, int totalFiles) {
				job.fileStarted(fileLabel, completedFiles, totalFiles);
			}
		};
	}

	private CompareJob register(CompareJob.Kind kind, int fileIndex) {
		this.jobs.values().removeIf(job -> job.isExpired(JOB_TIME_TO_LIVE));
		CompareJob job = new CompareJob(UUID.randomUUID().toString(), kind, fileIndex);
		this.jobs.put(job.getId(), job);
		return job;
	}

	private String describe(RuntimeException ex) {
		if (ex instanceof CompareException) {
			return ex.getMessage();
		}
		log.warn("Comparison job failed", ex);
		return "The comparison failed: " + ex.getMessage();
	}

	@PreDestroy
	void shutdown() {
		this.executor.shutdownNow();
	}

}
