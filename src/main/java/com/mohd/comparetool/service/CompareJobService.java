package com.mohd.comparetool.service;

import java.util.Optional;

/**
 * Runs comparisons in the background so the browser can poll a progress bar that shows the file that is currently
 * compared and the percentage of completion.
 */
public interface CompareJobService {

	/**
	 * Starts the comparison of all Excel workbooks of both folders.
	 * @param sourceFolder absolute path of the folder that contains the original workbooks
	 * @param targetFolder absolute path of the folder that contains the workbooks to verify
	 * @return the id of the job that is used to poll the progress and to collect the result
	 */
	String startFolderComparison(String sourceFolder, String targetFolder);

	/**
	 * Starts the comparison of a single file pair of an already stored folder comparison.
	 * @param sourceFolder absolute path of the source folder of the original comparison
	 * @param targetFolder absolute path of the target folder of the original comparison
	 * @param sourceFileName name of the source file of the pair, may be {@code null} when it was missing
	 * @param targetFileName name of the target file of the pair, may be {@code null} when it was missing
	 * @param fileIndex index of the pair in the stored comparison result
	 * @return the id of the job that is used to poll the progress and to collect the result
	 */
	String startFileComparison(String sourceFolder, String targetFolder, String sourceFileName, String targetFileName,
			int fileIndex);

	/**
	 * Looks up the state of a job.
	 * @param jobId id that was returned when the job was started
	 * @return the job, or an empty optional when the id is unknown or the job was already collected
	 */
	Optional<CompareJob> findJob(String jobId);

	/**
	 * Removes a job whose result was taken over, so the state does not pile up.
	 * @param jobId id that was returned when the job was started
	 */
	void discardJob(String jobId);

}
