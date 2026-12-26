package com.mohd.comparetool.controller;

import com.mohd.comparetool.model.CompareProgress;
import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareJob;
import com.mohd.comparetool.service.CompareJobService;
import com.mohd.comparetool.service.CompareService;
import com.mohd.comparetool.service.ConfigurationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Controller of the Excel Compare page.
 * <p>
 * The page offers two text fields (source folder and target folder) and a "Compare all files" button. The comparison
 * result is kept in the HTTP session so the details page can show the cell differences without running the comparison
 * again. The same folder pair can be stored with the "Save configuration" button and re-used later.
 * <p>
 * Both buttons are also available as asynchronous endpoints that return the id of a background job. The page polls
 * {@code /excel-compare/progress/{jobId}} to fill its progress popup with the current file name and the percentage of
 * completion; the synchronous endpoints stay in place as a fallback when JavaScript is not available.
 */
@Controller
@RequestMapping("/excel-compare")
public class ExcelCompareController {

	static final String COMPARISON_SESSION_KEY = "excelCompare.comparison";

	/**
	 * One-time message that is shown on the details page after a file was re-compared in the background.
	 */
	static final String DETAILS_MESSAGE_SESSION_KEY = "excelCompare.detailsMessage";

	static final String SOURCE_FOLDER_ATTRIBUTE = "sourceFolder";

	static final String TARGET_FOLDER_ATTRIBUTE = "targetFolder";

	/**
	 * Page of a finished folder comparison. The flag makes the page scroll down to the result table instead of showing
	 * the top of the form again.
	 */
	static final String RESULT_PAGE = "/excel-compare?showResult=true";

	private static final String FORM_VIEW = "excel-compare";

	private static final String DETAILS_VIEW = "excel-compare-details";

	private final CompareService compareService;

	private final CompareJobService compareJobService;

	private final ConfigurationService configurationService;

	public ExcelCompareController(CompareService compareService, CompareJobService compareJobService,
			ConfigurationService configurationService) {
		this.compareService = compareService;
		this.compareJobService = compareJobService;
		this.configurationService = configurationService;
	}

	@GetMapping
	public String showComparePage(Model model, HttpServletRequest request) {
		model.addAttribute("configurations", this.configurationService.findAll());
		HttpSession session = request.getSession(false);
		if (session != null) {
			// The message belongs to the details page of the file that was re-compared in the background.
			session.removeAttribute(DETAILS_MESSAGE_SESSION_KEY);
			if (session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison) {
				model.addAttribute("comparison", comparison);
				if (!model.containsAttribute(SOURCE_FOLDER_ATTRIBUTE)) {
					model.addAttribute(SOURCE_FOLDER_ATTRIBUTE, comparison.getSourceFolder());
				}
				if (!model.containsAttribute(TARGET_FOLDER_ATTRIBUTE)) {
					model.addAttribute(TARGET_FOLDER_ATTRIBUTE, comparison.getTargetFolder());
				}
			}
		}
		return FORM_VIEW;
	}

	@PostMapping("/compare")
	public String compare(@RequestParam(name = SOURCE_FOLDER_ATTRIBUTE, required = false) String sourceFolder,
			@RequestParam(name = TARGET_FOLDER_ATTRIBUTE, required = false) String targetFolder, HttpSession session,
			RedirectAttributes redirectAttributes) {
		String source = (sourceFolder != null) ? sourceFolder.strip() : "";
		String target = (targetFolder != null) ? targetFolder.strip() : "";
		redirectAttributes.addFlashAttribute(SOURCE_FOLDER_ATTRIBUTE, source);
		redirectAttributes.addFlashAttribute(TARGET_FOLDER_ATTRIBUTE, target);
		if (source.isEmpty() || target.isEmpty()) {
			session.removeAttribute(COMPARISON_SESSION_KEY);
			redirectAttributes.addFlashAttribute("errorMessage",
					"Please enter both the source folder and the target folder.");
			return "redirect:/excel-compare";
		}
		try {
			FolderComparisonResult comparison = this.compareService.compareFolders(source, target);
			session.setAttribute(COMPARISON_SESSION_KEY, comparison);
		}
		catch (CompareException ex) {
			session.removeAttribute(COMPARISON_SESSION_KEY);
			redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
		}
		return "redirect:/excel-compare";
	}

	@PostMapping("/compare/async")
	@ResponseBody
	public ResponseEntity<Map<String, String>> startAsyncComparison(
			@RequestParam(name = SOURCE_FOLDER_ATTRIBUTE, required = false) String sourceFolder,
			@RequestParam(name = TARGET_FOLDER_ATTRIBUTE, required = false) String targetFolder) {
		String source = (sourceFolder != null) ? sourceFolder.strip() : "";
		String target = (targetFolder != null) ? targetFolder.strip() : "";
		if (source.isEmpty() || target.isEmpty()) {
			return ResponseEntity.badRequest()
				.body(Map.of("errorMessage", "Please enter both the source folder and the target folder."));
		}
		return ResponseEntity.ok(Map.of("jobId", this.compareJobService.startFolderComparison(source, target)));
	}

	@PostMapping("/details/{fileIndex}/compare/async")
	@ResponseBody
	public ResponseEntity<Map<String, String>> startAsyncFileComparison(@PathVariable int fileIndex,
			HttpSession session) {
		if (!(session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison)
				|| fileIndex < 0 || fileIndex >= comparison.getFiles().size()) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND)
				.body(Map.of("errorMessage",
						"This comparison is no longer available. Please compare both folders again."));
		}
		FileComparisonResult previous = comparison.getFiles().get(fileIndex);
		String jobId = this.compareJobService.startFileComparison(comparison.getSourceFolder(),
				comparison.getTargetFolder(), previous.getSourceFileName(), previous.getTargetFileName(), fileIndex);
		return ResponseEntity.ok(Map.of("jobId", jobId));
	}

	/**
	 * Reports the progress of a background comparison. As soon as the job has finished, its result is stored in the HTTP
	 * session and the response carries the page the browser has to open next.
	 * @param jobId id that was returned when the job was started
	 * @param session session that keeps the comparison result
	 * @return the progress of the job, {@code 404} when the id is unknown or the job was already collected
	 */
	@GetMapping("/progress/{jobId}")
	@ResponseBody
	public ResponseEntity<CompareProgress> comparisonProgress(@PathVariable String jobId, HttpSession session) {
		CompareJob job = this.compareJobService.findJob(jobId).orElse(null);
		if (job == null) {
			return ResponseEntity.notFound().build();
		}
		if (!job.isFinished()) {
			return ResponseEntity.ok(progress(job, null));
		}
		this.compareJobService.discardJob(jobId);
		if (job.getErrorMessage() != null) {
			return ResponseEntity.ok(progress(job, null));
		}
		if (job.isFolderComparison()) {
			session.setAttribute(COMPARISON_SESSION_KEY, job.getFolderResult());
			return ResponseEntity.ok(progress(job, RESULT_PAGE));
		}
		return ResponseEntity.ok(progress(job, storeFileComparison(job, session)));
	}

	private CompareProgress progress(CompareJob job, String redirectUrl) {
		return new CompareProgress(job.getCurrentFileName(), job.getCompletedFiles(), job.getTotalFiles(),
				job.isFinished(), job.getErrorMessage(), redirectUrl);
	}

	/**
	 * Replaces the refreshed row of a single-file comparison in the session and returns the details page to open.
	 */
	private String storeFileComparison(CompareJob job, HttpSession session) {
		int fileIndex = job.getFileIndex();
		if (!(session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison)
				|| fileIndex < 0 || fileIndex >= comparison.getFiles().size()
				|| job.getFileResult() == null) {
			return "/excel-compare";
		}
		List<FileComparisonResult> files = new ArrayList<>(comparison.getFiles());
		files.set(fileIndex, job.getFileResult());
		session.setAttribute(COMPARISON_SESSION_KEY, new FolderComparisonResult(comparison.getSourceFolder(),
				comparison.getTargetFolder(), LocalDateTime.now(), files));
		session.setAttribute(DETAILS_MESSAGE_SESSION_KEY, "File re-compared: " + fileLabel(job.getFileResult()));
		return "/excel-compare/details/" + fileIndex;
	}

	@PostMapping("/configurations")
	public String saveConfiguration(@RequestParam(name = SOURCE_FOLDER_ATTRIBUTE, required = false) String sourceFolder,
			@RequestParam(name = TARGET_FOLDER_ATTRIBUTE, required = false) String targetFolder,
			RedirectAttributes redirectAttributes) {
		String source = (sourceFolder != null) ? sourceFolder.strip() : "";
		String target = (targetFolder != null) ? targetFolder.strip() : "";
		redirectAttributes.addFlashAttribute(SOURCE_FOLDER_ATTRIBUTE, source);
		redirectAttributes.addFlashAttribute(TARGET_FOLDER_ATTRIBUTE, target);
		if (source.isEmpty() || target.isEmpty()) {
			redirectAttributes.addFlashAttribute("errorMessage",
					"Please enter both the source folder and the target folder.");
			return "redirect:/excel-compare";
		}
		try {
			this.configurationService.save(source, target);
			redirectAttributes.addFlashAttribute("successMessage", "Configuration saved.");
		}
		catch (DataAccessException ex) {
			redirectAttributes.addFlashAttribute("errorMessage",
					"Configuration could not be saved: " + ex.getMessage());
		}
		return "redirect:/excel-compare";
	}

	@GetMapping("/configurations/{configurationId}")
	public String useConfiguration(@PathVariable long configurationId, RedirectAttributes redirectAttributes) {
		this.configurationService.findById(configurationId).ifPresent(configuration -> {
			redirectAttributes.addFlashAttribute(SOURCE_FOLDER_ATTRIBUTE, configuration.getSourceFolder());
			redirectAttributes.addFlashAttribute(TARGET_FOLDER_ATTRIBUTE, configuration.getTargetFolder());
		});
		return "redirect:/excel-compare";
	}

	@PostMapping("/configurations/{configurationId}/delete")
	public String deleteConfiguration(@PathVariable long configurationId, RedirectAttributes redirectAttributes) {
		try {
			boolean deleted = this.configurationService.delete(configurationId);
			redirectAttributes.addFlashAttribute("successMessage",
					deleted ? "Configuration deleted." : "Configuration was not found.");
		}
		catch (DataAccessException ex) {
			redirectAttributes.addFlashAttribute("errorMessage",
					"Configuration could not be deleted: " + ex.getMessage());
		}
		return "redirect:/excel-compare";
	}

	@PostMapping("/details/{fileIndex}/compare")
	public String compareSelectedFile(@PathVariable int fileIndex, HttpSession session,
			RedirectAttributes redirectAttributes) {
		if (!(session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison)
				|| fileIndex < 0 || fileIndex >= comparison.getFiles().size()) {
			return "redirect:/excel-compare";
		}
		FileComparisonResult previous = comparison.getFiles().get(fileIndex);
		try {
			FileComparisonResult refreshed = this.compareService.compareFile(comparison.getSourceFolder(),
					comparison.getTargetFolder(), previous.getSourceFileName(), previous.getTargetFileName());
			List<FileComparisonResult> files = new ArrayList<>(comparison.getFiles());
			files.set(fileIndex, refreshed);
			session.setAttribute(COMPARISON_SESSION_KEY, new FolderComparisonResult(comparison.getSourceFolder(),
					comparison.getTargetFolder(), LocalDateTime.now(), files));
			redirectAttributes.addFlashAttribute("successMessage", "File re-compared: " + fileLabel(refreshed));
		}
		catch (CompareException ex) {
			redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
		}
		return "redirect:/excel-compare/details/" + fileIndex;
	}

	private String fileLabel(FileComparisonResult file) {
		return (file.getSourceFileName() != null) ? file.getSourceFileName() : file.getTargetFileName();
	}

	@GetMapping("/details/{fileIndex}")
	public String showDetails(@PathVariable int fileIndex, Model model, HttpSession session) {
		if (!(session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison)
				|| fileIndex < 0 || fileIndex >= comparison.getFiles().size()) {
			return "redirect:/excel-compare";
		}
		model.addAttribute("comparison", comparison);
		model.addAttribute("file", comparison.getFiles().get(fileIndex));
		model.addAttribute("fileIndex", fileIndex);
		if (!model.containsAttribute("successMessage")
				&& session.getAttribute(DETAILS_MESSAGE_SESSION_KEY) instanceof String message) {
			model.addAttribute("successMessage", message);
			session.removeAttribute(DETAILS_MESSAGE_SESSION_KEY);
		}
		return DETAILS_VIEW;
	}

}
