package com.mohd.comparetool.service.impl;

import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareJob;
import com.mohd.comparetool.service.CompareJobService;
import com.mohd.comparetool.service.CompareProgressListener;
import com.mohd.comparetool.service.CompareService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

class CompareJobServiceImplTest {

	private static final String SOURCE_FOLDER = "C:\\reports\\source";

	private static final String TARGET_FOLDER = "C:\\reports\\target";

	private final CompareService compareService = mock(CompareService.class);

	private final CompareJobService compareJobService = new CompareJobServiceImpl(this.compareService);

	@Test
	void startFolderComparisonCompletesTheJobWithTheResult() throws InterruptedException {
		FolderComparisonResult result = new FolderComparisonResult(SOURCE_FOLDER, TARGET_FOLDER,
				LocalDateTime.of(2026, 12, 26, 10, 15),
				List.of(new FileComparisonResult("sales.xlsx", "sales.xlsx", List.of(), List.of(), false),
						new FileComparisonResult("orders.xlsx", "orders.xlsx", List.of(), List.of(), false)));
		given(this.compareService.compareFolders(eq(SOURCE_FOLDER), eq(TARGET_FOLDER), any(CompareProgressListener.class)))
			.willAnswer(invocation -> {
				CompareProgressListener listener = invocation.getArgument(2);
				listener.onFilesDiscovered(2);
				listener.onFileStarted("sales.xlsx", 0, 2);
				listener.onFileStarted("orders.xlsx", 1, 2);
				return result;
			});

		String jobId = this.compareJobService.startFolderComparison(SOURCE_FOLDER, TARGET_FOLDER);
		CompareJob job = awaitFinished(jobId);

		assertThat(job.getKind()).isEqualTo(CompareJob.Kind.FOLDER);
		assertThat(job.isFolderComparison()).isTrue();
		assertThat(job.getErrorMessage()).isNull();
		assertThat(job.getFolderResult()).isSameAs(result);
		assertThat(job.getTotalFiles()).isEqualTo(2);
		assertThat(job.getCompletedFiles()).isEqualTo(2);
		assertThat(job.isFinished()).isTrue();
	}

	@Test
	void startFileComparisonKeepsTheFileIndexAndTheResult() throws InterruptedException {
		FileComparisonResult result = new FileComparisonResult("sales.xlsx", "sales.xlsx", List.of(), List.of(),
				false);
		given(this.compareService.compareFile(eq(SOURCE_FOLDER), eq(TARGET_FOLDER), eq("sales.xlsx"), eq("sales.xlsx"),
				any(CompareProgressListener.class))).willReturn(result);

		String jobId = this.compareJobService.startFileComparison(SOURCE_FOLDER, TARGET_FOLDER, "sales.xlsx",
				"sales.xlsx", 3);
		CompareJob job = awaitFinished(jobId);

		assertThat(job.isFolderComparison()).isFalse();
		assertThat(job.getFileIndex()).isEqualTo(3);
		assertThat(job.getFileResult()).isSameAs(result);
		assertThat(job.getTotalFiles()).isEqualTo(1);
		assertThat(job.getCompletedFiles()).isEqualTo(1);
	}

	@Test
	void comparisonErrorsEndTheJobWithTheirMessage() throws InterruptedException {
		given(this.compareService.compareFolders(eq(SOURCE_FOLDER), eq(TARGET_FOLDER), any(CompareProgressListener.class)))
			.willThrow(new CompareException("Target folder does not exist or is not a directory: " + TARGET_FOLDER));

		String jobId = this.compareJobService.startFolderComparison(SOURCE_FOLDER, TARGET_FOLDER);
		CompareJob job = awaitFinished(jobId);

		assertThat(job.isFinished()).isTrue();
		assertThat(job.getErrorMessage())
			.isEqualTo("Target folder does not exist or is not a directory: " + TARGET_FOLDER);
		assertThat(job.getFolderResult()).isNull();
	}

	@Test
	void unexpectedErrorsAreReportedAsAFailedJob() throws InterruptedException {
		given(this.compareService.compareFolders(eq(SOURCE_FOLDER), eq(TARGET_FOLDER), any(CompareProgressListener.class)))
			.willThrow(new IllegalStateException("boom"));

		String jobId = this.compareJobService.startFolderComparison(SOURCE_FOLDER, TARGET_FOLDER);
		CompareJob job = awaitFinished(jobId);

		assertThat(job.isFinished()).isTrue();
		assertThat(job.getErrorMessage()).isEqualTo("The comparison failed: boom");
	}

	@Test
	void discardJobRemovesTheJobState() {
		given(this.compareService.compareFolders(eq(SOURCE_FOLDER), eq(TARGET_FOLDER), any(CompareProgressListener.class)))
			.willReturn(new FolderComparisonResult(SOURCE_FOLDER, TARGET_FOLDER, LocalDateTime.now(), List.of()));

		String jobId = this.compareJobService.startFolderComparison(SOURCE_FOLDER, TARGET_FOLDER);

		assertThat(this.compareJobService.findJob(jobId)).isPresent();

		this.compareJobService.discardJob(jobId);

		assertThat(this.compareJobService.findJob(jobId)).isEmpty();
		assertThat(this.compareJobService.findJob(null)).isEmpty();
	}

	private CompareJob awaitFinished(String jobId) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (System.nanoTime() < deadline) {
			CompareJob job = this.compareJobService.findJob(jobId).orElse(null);
			if (job != null && job.isFinished()) {
				return job;
			}
			Thread.sleep(10);
		}
		throw new AssertionError("The comparison job did not finish in time");
	}

}
