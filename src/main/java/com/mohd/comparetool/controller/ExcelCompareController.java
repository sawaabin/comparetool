package com.mohd.comparetool.controller;

import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Controller of the Excel Compare page.
 * <p>
 * The page offers two text fields (source folder and target folder) and a "Compare all files" button. The comparison
 * result is kept in the HTTP session so the details page can show the cell differences without running the comparison
 * again.
 */
@Controller
@RequestMapping("/excel-compare")
public class ExcelCompareController {

	static final String COMPARISON_SESSION_KEY = "excelCompare.comparison";

	static final String SOURCE_FOLDER_ATTRIBUTE = "sourceFolder";

	static final String TARGET_FOLDER_ATTRIBUTE = "targetFolder";

	private static final String FORM_VIEW = "excel-compare";

	private static final String DETAILS_VIEW = "excel-compare-details";

	private final CompareService compareService;

	public ExcelCompareController(CompareService compareService) {
		this.compareService = compareService;
	}

	@GetMapping
	public String showComparePage(Model model, HttpSession session) {
		if (session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison) {
			model.addAttribute("comparison", comparison);
			if (!model.containsAttribute(SOURCE_FOLDER_ATTRIBUTE)) {
				model.addAttribute(SOURCE_FOLDER_ATTRIBUTE, comparison.getSourceFolder());
			}
			if (!model.containsAttribute(TARGET_FOLDER_ATTRIBUTE)) {
				model.addAttribute(TARGET_FOLDER_ATTRIBUTE, comparison.getTargetFolder());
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

	@GetMapping("/details/{fileIndex}")
	public String showDetails(@PathVariable int fileIndex, Model model, HttpSession session) {
		if (!(session.getAttribute(COMPARISON_SESSION_KEY) instanceof FolderComparisonResult comparison)
				|| fileIndex < 0 || fileIndex >= comparison.getFiles().size()) {
			return "redirect:/excel-compare";
		}
		model.addAttribute("comparison", comparison);
		model.addAttribute("file", comparison.getFiles().get(fileIndex));
		model.addAttribute("fileIndex", fileIndex);
		return DETAILS_VIEW;
	}

}
