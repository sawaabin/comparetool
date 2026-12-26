package com.mohd.comparetool.controller;

import com.mohd.comparetool.model.CellDifference;
import com.mohd.comparetool.model.CompareConfiguration;
import com.mohd.comparetool.model.CompareStatus;
import com.mohd.comparetool.model.FileComparisonResult;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.service.CompareException;
import com.mohd.comparetool.service.CompareJob;
import com.mohd.comparetool.service.CompareJobService;
import com.mohd.comparetool.service.CompareService;
import com.mohd.comparetool.service.ConfigurationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;


import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest({ ExcelCompareController.class, HomeController.class })
class ExcelCompareControllerTest {

	private static final String SOURCE_FOLDER = "C:\\reports\\source";

	private static final String TARGET_FOLDER = "C:\\reports\\target";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CompareService compareService;

	@MockitoBean
	private CompareJobService compareJobService;

	@MockitoBean
	private ConfigurationService configurationService;

	@Test
	void homePageIsServed() throws Exception {
		this.mockMvc.perform(get("/"))
			.andExpect(status().isOk())
			.andExpect(view().name("home"));
	}

	@Test
	void aboutPageIsServed() throws Exception {
		this.mockMvc.perform(get("/about"))
			.andExpect(status().isOk())
			.andExpect(view().name("about"));
	}

	@Test
	void toolsPageIsServed() throws Exception {
		this.mockMvc.perform(get("/tools"))
			.andExpect(status().isOk())
			.andExpect(view().name("tools"));
	}

	@Test
	void showComparePageRendersEmptyForm() throws Exception {
		this.mockMvc.perform(get("/excel-compare"))
			.andExpect(status().isOk())
			.andExpect(view().name("excel-compare"))
			.andExpect(model().attributeDoesNotExist("comparison"));
	}

	@Test
	void compareStoresResultInSessionAndRedirects() throws Exception {
		FolderComparisonResult comparison = comparison();
		given(this.compareService.compareFolders(SOURCE_FOLDER, TARGET_FOLDER)).willReturn(comparison);

		MvcResult result = this.mockMvc
			.perform(post("/excel-compare/compare").param("sourceFolder", SOURCE_FOLDER)
				.param("targetFolder", TARGET_FOLDER))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("sourceFolder", SOURCE_FOLDER))
			.andExpect(flash().attribute("targetFolder", TARGET_FOLDER))
			.andReturn();

		assertThat(result.getRequest().getSession(false).getAttribute(ExcelCompareController.COMPARISON_SESSION_KEY))
			.isSameAs(comparison);
	}

	@Test
	void compareShowsErrorWhenFolderCannotBeRead() throws Exception {
		given(this.compareService.compareFolders(SOURCE_FOLDER, TARGET_FOLDER))
			.willThrow(new CompareException("Target folder does not exist or is not a directory: " + TARGET_FOLDER));

		this.mockMvc
			.perform(post("/excel-compare/compare").param("sourceFolder", SOURCE_FOLDER)
				.param("targetFolder", TARGET_FOLDER))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("errorMessage",
					"Target folder does not exist or is not a directory: " + TARGET_FOLDER));
	}

	@Test
	void compareRequiresBothFolderFields() throws Exception {
		MvcResult result = this.mockMvc
			.perform(post("/excel-compare/compare").param("sourceFolder", "   ").param("targetFolder", ""))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("errorMessage",
					"Please enter both the source folder and the target folder."))
			.andReturn();

		assertThat(result.getRequest().getSession(false).getAttribute(ExcelCompareController.COMPARISON_SESSION_KEY))
			.isNull();
		verifyNoInteractions(this.compareService);
	}

	@Test
	void showComparePageReusesStoredResult() throws Exception {
		FolderComparisonResult comparison = comparison();
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison);

		this.mockMvc.perform(get("/excel-compare").session(session))
			.andExpect(status().isOk())
			.andExpect(view().name("excel-compare"))
			.andExpect(model().attribute("comparison", comparison))
			.andExpect(model().attribute("sourceFolder", SOURCE_FOLDER))
			.andExpect(model().attribute("targetFolder", TARGET_FOLDER));
	}

	@Test
	void detailsShowsTheSelectedFile() throws Exception {
		FolderComparisonResult comparison = comparison();
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison);

		this.mockMvc.perform(get("/excel-compare/details/1").session(session))
			.andExpect(status().isOk())
			.andExpect(view().name("excel-compare-details"))
			.andExpect(model().attribute("file", comparison.getFiles().get(1)))
			.andExpect(model().attribute("fileIndex", 1));
	}

	@Test
	void detailsRedirectsToComparePageWithoutStoredResult() throws Exception {
		this.mockMvc.perform(get("/excel-compare/details/0"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"));
	}

	@Test
	void detailsRedirectsToComparePageForUnknownIndexOfFile() throws Exception {
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison());

		this.mockMvc.perform(get("/excel-compare/details/9").session(session))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"));
	}

	@Test
	void saveConfigurationStoresFoldersAndShowsSuccessMessage() throws Exception {
		given(this.configurationService.save(SOURCE_FOLDER, TARGET_FOLDER))
			.willReturn(CompareConfiguration.of(SOURCE_FOLDER, TARGET_FOLDER));

		this.mockMvc
			.perform(post("/excel-compare/configurations").param("sourceFolder", SOURCE_FOLDER)
				.param("targetFolder", TARGET_FOLDER))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("successMessage", "Configuration saved."))
			.andExpect(flash().attribute("sourceFolder", SOURCE_FOLDER))
			.andExpect(flash().attribute("targetFolder", TARGET_FOLDER));
	}

	@Test
	void saveConfigurationRequiresBothFolderFields() throws Exception {
		this.mockMvc
			.perform(post("/excel-compare/configurations").param("sourceFolder", " ").param("targetFolder", ""))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("errorMessage",
					"Please enter both the source folder and the target folder."));

		verifyNoInteractions(this.configurationService);
	}

	@Test
	void showComparePageListsSavedConfigurations() throws Exception {
		CompareConfiguration configuration = new CompareConfiguration(7L, SOURCE_FOLDER, TARGET_FOLDER,
				LocalDateTime.of(2026, 12, 25, 9, 30));
		given(this.configurationService.findAll()).willReturn(List.of(configuration));

		this.mockMvc.perform(get("/excel-compare"))
			.andExpect(status().isOk())
			.andExpect(model().attribute("configurations", List.of(configuration)));
	}

	@Test
	void useConfigurationFillsTheFormWithTheSavedFolders() throws Exception {
		given(this.configurationService.findById(7L))
			.willReturn(Optional.of(CompareConfiguration.of(SOURCE_FOLDER, TARGET_FOLDER)));

		this.mockMvc.perform(get("/excel-compare/configurations/7"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("sourceFolder", SOURCE_FOLDER))
			.andExpect(flash().attribute("targetFolder", TARGET_FOLDER));
	}

	@Test
	void useConfigurationRedirectsWhenTheConfigurationIsUnknown() throws Exception {
		given(this.configurationService.findById(99L)).willReturn(Optional.empty());

		this.mockMvc.perform(get("/excel-compare/configurations/99"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"));
	}

	@Test
	void deleteConfigurationRedirectsWithSuccessMessage() throws Exception {
		given(this.configurationService.delete(7L)).willReturn(true);

		this.mockMvc.perform(post("/excel-compare/configurations/7/delete"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("successMessage", "Configuration deleted."));
	}

	@Test
	void deleteConfigurationReportsAnUnknownConfiguration() throws Exception {
		given(this.configurationService.delete(99L)).willReturn(false);

		this.mockMvc.perform(post("/excel-compare/configurations/99/delete"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andExpect(flash().attribute("successMessage", "Configuration was not found."));
	}

	@Test
	void compareSelectedFileRefreshesTheStoredComparison() throws Exception {
		FolderComparisonResult comparison = comparison();
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison);
		FileComparisonResult refreshed = new FileComparisonResult("sales.xlsx", "sales.xlsx", List.of(), List.of(),
				false);
		given(this.compareService.compareFile(SOURCE_FOLDER, TARGET_FOLDER, "sales.xlsx", "sales.xlsx"))
			.willReturn(refreshed);

		this.mockMvc.perform(post("/excel-compare/details/1/compare").session(session))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare/details/1"))
			.andExpect(flash().attribute("successMessage", "File re-compared: sales.xlsx"));

		FolderComparisonResult stored = (FolderComparisonResult) session
			.getAttribute(ExcelCompareController.COMPARISON_SESSION_KEY);
		assertThat(stored.getFiles()).hasSize(2);
		assertThat(stored.getFiles().get(0)).isSameAs(comparison.getFiles().get(0));
		assertThat(stored.getFiles().get(1)).isSameAs(refreshed);
		assertThat(stored.getFiles().get(1).getStatus()).isEqualTo(CompareStatus.MATCH);
	}

	@Test
	void compareSelectedFileShowsAnErrorWhenTheFileIsGone() throws Exception {
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison());
		given(this.compareService.compareFile(SOURCE_FOLDER, TARGET_FOLDER, "sales.xlsx", "sales.xlsx"))
			.willThrow(new CompareException("'sales.xlsx' was not found in the source or the target folder"));

		this.mockMvc.perform(post("/excel-compare/details/1/compare").session(session))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare/details/1"))
			.andExpect(flash().attribute("errorMessage",
					"'sales.xlsx' was not found in the source or the target folder"));
	}

	@Test
	void compareSelectedFileRedirectsWithoutStoredComparison() throws Exception {
		this.mockMvc.perform(post("/excel-compare/details/0/compare"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"));
	}

	@Test
	void startAsyncComparisonReturnsTheJobId() throws Exception {
		given(this.compareJobService.startFolderComparison(SOURCE_FOLDER, TARGET_FOLDER)).willReturn("job-1");

		this.mockMvc
			.perform(post("/excel-compare/compare/async").param("sourceFolder", SOURCE_FOLDER)
				.param("targetFolder", TARGET_FOLDER))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.jobId").value("job-1"));
	}

	@Test
	void startAsyncComparisonRequiresBothFolderFields() throws Exception {
		this.mockMvc
			.perform(post("/excel-compare/compare/async").param("sourceFolder", "   ").param("targetFolder", ""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorMessage")
				.value("Please enter both the source folder and the target folder."));

		verifyNoInteractions(this.compareJobService);
	}

	@Test
	void startAsyncFileComparisonReturnsTheJobId() throws Exception {
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison());
		given(this.compareJobService.startFileComparison(SOURCE_FOLDER, TARGET_FOLDER, "sales.xlsx", "sales.xlsx", 1))
			.willReturn("job-2");

		this.mockMvc.perform(post("/excel-compare/details/1/compare/async").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.jobId").value("job-2"));
	}

	@Test
	void startAsyncFileComparisonRejectsAMissingComparison() throws Exception {
		this.mockMvc.perform(post("/excel-compare/details/1/compare/async"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.errorMessage")
				.value("This comparison is no longer available. Please compare both folders again."));

		verifyNoInteractions(this.compareJobService);
	}

	@Test
	void progressOfARunningJobReportsTheCurrentFileAndPercentage() throws Exception {
		CompareJob job = new CompareJob("job-1", CompareJob.Kind.FOLDER, -1);
		job.filesDiscovered(2);
		job.fileStarted("sales.xlsx", 1, 2);
		given(this.compareJobService.findJob("job-1")).willReturn(Optional.of(job));

		this.mockMvc.perform(get("/excel-compare/progress/job-1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.currentFileName").value("sales.xlsx"))
			.andExpect(jsonPath("$.completedFiles").value(1))
			.andExpect(jsonPath("$.totalFiles").value(2))
			.andExpect(jsonPath("$.percentage").value(75))
			.andExpect(jsonPath("$.finished").value(false));
	}

	@Test
	void progressOfAFinishedFolderJobStoresTheResultAndReturnsTheRedirect() throws Exception {
		FolderComparisonResult completion = comparison();
		CompareJob job = new CompareJob("job-1", CompareJob.Kind.FOLDER, -1);
		job.filesDiscovered(2);
		job.completed(completion);
		given(this.compareJobService.findJob("job-1")).willReturn(Optional.of(job));

		MockHttpSession session = new MockHttpSession();

		this.mockMvc.perform(get("/excel-compare/progress/job-1").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.finished").value(true))
			.andExpect(jsonPath("$.percentage").value(100))
			.andExpect(jsonPath("$.redirectUrl").value("/excel-compare?showResult=true"));

		assertThat(session.getAttribute(ExcelCompareController.COMPARISON_SESSION_KEY)).isSameAs(completion);
		verify(this.compareJobService).discardJob("job-1");
	}

	@Test
	void progressOfAFinishedFileJobReplacesTheStoredRow() throws Exception {
		FolderComparisonResult stored = comparison();
		FileComparisonResult refreshed = new FileComparisonResult("sales.xlsx", "sales.xlsx", List.of(), List.of(),
				false);
		CompareJob job = new CompareJob("job-2", CompareJob.Kind.FILE, 1);
		job.filesDiscovered(1);
		job.fileStarted("sales.xlsx", 0, 1);
		job.completed(refreshed);
		given(this.compareJobService.findJob("job-2")).willReturn(Optional.of(job));

		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, stored);

		this.mockMvc.perform(get("/excel-compare/progress/job-2").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.finished").value(true))
			.andExpect(jsonPath("$.redirectUrl").value("/excel-compare/details/1"));

		FolderComparisonResult updated = (FolderComparisonResult) session
			.getAttribute(ExcelCompareController.COMPARISON_SESSION_KEY);
		assertThat(updated.getFiles().get(0)).isSameAs(stored.getFiles().get(0));
		assertThat(updated.getFiles().get(1)).isSameAs(refreshed);
		assertThat(session.getAttribute(ExcelCompareController.DETAILS_MESSAGE_SESSION_KEY))
			.isEqualTo("File re-compared: sales.xlsx");
		verify(this.compareJobService).discardJob("job-2");
	}

	@Test
	void progressOfAFailedJobReportsTheErrorMessage() throws Exception {
		CompareJob job = new CompareJob("job-1", CompareJob.Kind.FOLDER, -1);
		job.failed("Target folder does not exist or is not a directory: " + TARGET_FOLDER);
		given(this.compareJobService.findJob("job-1")).willReturn(Optional.of(job));

		this.mockMvc.perform(get("/excel-compare/progress/job-1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.finished").value(true))
			.andExpect(jsonPath("$.errorMessage")
				.value("Target folder does not exist or is not a directory: " + TARGET_FOLDER));

		verify(this.compareJobService).discardJob("job-1");
	}

	@Test
	void progressOfAnUnknownJobIsNotFound() throws Exception {
		given(this.compareJobService.findJob("gone")).willReturn(Optional.empty());

		this.mockMvc.perform(get("/excel-compare/progress/gone"))
			.andExpect(status().isNotFound());
	}

	@Test
	void detailsPageShowsTheRecompareMessageOfABackgroundJobOnce() throws Exception {
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(ExcelCompareController.COMPARISON_SESSION_KEY, comparison());
		session.setAttribute(ExcelCompareController.DETAILS_MESSAGE_SESSION_KEY, "File re-compared: sales.xlsx");

		this.mockMvc.perform(get("/excel-compare/details/1").session(session))
			.andExpect(status().isOk())
			.andExpect(model().attribute("successMessage", "File re-compared: sales.xlsx"));

		assertThat(session.getAttribute(ExcelCompareController.DETAILS_MESSAGE_SESSION_KEY)).isNull();
	}

	private FolderComparisonResult comparison() {

		FileComparisonResult match = new FileComparisonResult("same.xlsx", "same.xlsx", List.of(), List.of(), false);
		FileComparisonResult mismatch = new FileComparisonResult("sales.xlsx", "sales.xlsx",
				List.of(new CellDifference("Sheet1", 2, "B", "120.5", "99")), List.of(), false);
		return new FolderComparisonResult(SOURCE_FOLDER, TARGET_FOLDER, LocalDateTime.of(2026, 12, 25, 10, 15),
				List.of(match, mismatch));
	}


}
