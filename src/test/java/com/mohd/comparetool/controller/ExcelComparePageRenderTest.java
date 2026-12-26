package com.mohd.comparetool.controller;

import com.mohd.comparetool.model.CompareConfiguration;
import com.mohd.comparetool.model.FolderComparisonResult;
import com.mohd.comparetool.repository.CompareConfigurationRepository;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Renders the real Thymeleaf pages with the real {@code CompareService} to make sure the complete flow works.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExcelComparePageRenderTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private CompareConfigurationRepository configurationRepository;

	@TempDir
	Path sourceFolder;

	@TempDir
	Path targetFolder;

	@Test
	void comparePageShowsResultTableAndDetailsPageShowsCellDifferences() throws Exception {
		writeWorkbook(this.sourceFolder.resolve("sales.xlsx"), new Object[][] { { "Region" }, { "North" } });
		writeWorkbook(this.targetFolder.resolve("sales.xlsx"), new Object[][] { { "Region" }, { "South" } });
		writeWorkbook(this.sourceFolder.resolve("same.xlsx"), new Object[][] { { "Region", "Amount" } });
		writeWorkbook(this.targetFolder.resolve("same.xlsx"), new Object[][] { { "Region", "Amount" } });

		MvcResult compareResult = this.mockMvc
			.perform(post("/excel-compare/compare").param("sourceFolder", this.sourceFolder.toString())
				.param("targetFolder", this.targetFolder.toString()))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andReturn();

		MockHttpSession session = (MockHttpSession) compareResult.getRequest().getSession(false);

		this.mockMvc.perform(get("/excel-compare").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Excel Compare")))
			.andExpect(content().string(containsString("Compare all files")))
			.andExpect(content().string(containsString("sales.xlsx")))
			.andExpect(content().string(containsString("same.xlsx")))
			.andExpect(content().string(containsString("Row differences")))
			.andExpect(content().string(containsString("Cell differences")))
			.andExpect(content().string(containsString("site-nav")))
			.andExpect(content().string(containsString("href=\"/about\"")))
			.andExpect(content().string(containsString("href=\"/tools\"")))
			.andExpect(content().string(containsString("/images/sawaab-logo.svg")))
			.andExpect(content().string(containsString("badge--match")))
			.andExpect(content().string(containsString("badge--mismatch")))
			.andExpect(content().string(containsString("id=\"comparison-result\"")))
			.andExpect(content().string(containsString("/excel-compare/details/0")));

		this.mockMvc.perform(get("/excel-compare/details/0").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("site-nav")))
			.andExpect(content().string(containsString("Cell differences")))
			.andExpect(content().string(containsString("Row differences")))
			.andExpect(content().string(containsString("North")))
			.andExpect(content().string(containsString("South")))
			.andExpect(content().string(containsString("Back to comparison")));
	}

	@Test
	void homePageShowsTheMainMenuAndTheExcelCompareTool() throws Exception {
		this.mockMvc.perform(get("/"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Compare Tools")))
			.andExpect(content().string(containsString("site-brand")))
			.andExpect(content().string(containsString("hero__logo")))
			.andExpect(content().string(containsString("/images/sawaab-logo.svg")))
			.andExpect(content().string(containsString("href=\"/about\"")))
			.andExpect(content().string(containsString("href=\"/tools\"")))
			.andExpect(content().string(containsString("/actuator/shutdown")))
			.andExpect(content().string(containsString(">Shutdown<")))
			.andExpect(content().string(containsString("Open Excel Compare")))
			.andExpect(content().string(containsString("href=\"/excel-compare\"")));
	}

	@Test
	void aboutPageExplainsTheOpenSourceProject() throws Exception {
		this.mockMvc.perform(get("/about"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("open source")))
			.andExpect(content().string(containsString("Apache POI")))
			.andExpect(content().string(containsString("Mohd")))
			.andExpect(content().string(containsString("https://sawaab.in")))
			.andExpect(content().string(containsString("creator-links")));
	}

	@Test
	void toolsPageListsTheExcelCompareTool() throws Exception {
		this.mockMvc.perform(get("/tools"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Excel Compare")))
			.andExpect(content().string(containsString("Open Excel Compare")))
			.andExpect(content().string(containsString("href=\"/excel-compare\"")));
	}

	@Test
	void logosAreServed() throws Exception {
		this.mockMvc.perform(get("/images/sawaab-logo.svg"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Sawaab.in badge")));
		this.mockMvc.perform(get("/images/logo.svg"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("<svg")));
	}

	@Test
	void stylesheetIsServed() throws Exception {
		this.mockMvc.perform(get("/css/compare.css"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString(".result-table")))
			.andExpect(content().string(containsString(".confirm-actions")))
			.andExpect(content().string(containsString(".btn-danger")));
	}

	@Test
	void saveConfigurationButtonPersistsTheFoldersAndListsThemOnThePage() throws Exception {
		String source = this.sourceFolder.toString();
		String target = this.targetFolder.toString();

		MvcResult saveResult = this.mockMvc
			.perform(post("/excel-compare/configurations").param("sourceFolder", source).param("targetFolder", target))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andReturn();

		assertThat(this.configurationRepository.findBySourceFolderAndTargetFolder(source, target)).isPresent();

		MockHttpSession session = (MockHttpSession) saveResult.getRequest().getSession(false);

		this.mockMvc.perform(get("/excel-compare").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Configuration saved.")))
			.andExpect(content().string(containsString("Saved configurations")))
			.andExpect(content().string(containsString("Save configuration")))
			.andExpect(content().string(containsString("/excel-compare/configurations/")))
			.andExpect(content().string(containsString("/delete")))
			.andExpect(content().string(containsString("link-button--danger")));
	}

	@Test
	void deleteConfigurationButtonRemovesTheSavedRow() throws Exception {
		CompareConfiguration saved = this.configurationRepository
			.save(CompareConfiguration.of("C:\\delete-source", "C:\\delete-target"));

		MvcResult deleteResult = this.mockMvc
			.perform(post("/excel-compare/configurations/" + saved.getId() + "/delete"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare"))
			.andReturn();

		assertThat(this.configurationRepository.findById(saved.getId())).isEmpty();

		MockHttpSession session = (MockHttpSession) deleteResult.getRequest().getSession(false);

		this.mockMvc.perform(get("/excel-compare").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Configuration deleted.")));
	}

	@Test
	void compareFileButtonRecomparesTheSelectedWorkbook() throws Exception {
		writeWorkbook(this.sourceFolder.resolve("report.xlsx"), new Object[][] { { "Status" }, { "Open" } });
		Path targetFile = this.targetFolder.resolve("report_77.xlsx");
		writeWorkbook(targetFile, new Object[][] { { "Status" }, { "Closed" } });

		MvcResult compareResult = this.mockMvc
			.perform(post("/excel-compare/compare").param("sourceFolder", this.sourceFolder.toString())
				.param("targetFolder", this.targetFolder.toString()))
			.andExpect(status().is3xxRedirection())
			.andReturn();

		MockHttpSession session = (MockHttpSession) compareResult.getRequest().getSession(false);

		this.mockMvc.perform(get("/excel-compare/details/0").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("badge--mismatch")))
			.andExpect(content().string(containsString("Compare file")))
			.andExpect(content().string(containsString("/excel-compare/details/0/compare")));

		writeWorkbook(targetFile, new Object[][] { { "Status" }, { "Open" } });

		this.mockMvc.perform(post("/excel-compare/details/0/compare").session(session))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/excel-compare/details/0"));

		this.mockMvc.perform(get("/excel-compare/details/0").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("File re-compared: report.xlsx")))
			.andExpect(content().string(containsString("badge--match")))
			.andExpect(content().string(containsString("No cell differences were found")));
	}

	@Test
	void comparePagesRenderTheProgressPopupAndItsScript() throws Exception {
		writeWorkbook(this.sourceFolder.resolve("report.xlsx"), new Object[][] { { "Status" } });
		writeWorkbook(this.targetFolder.resolve("report.xlsx"), new Object[][] { { "Status" } });

		MvcResult compareResult = this.mockMvc
			.perform(post("/excel-compare/compare").param("sourceFolder", this.sourceFolder.toString())
				.param("targetFolder", this.targetFolder.toString()))
			.andExpect(status().is3xxRedirection())
			.andReturn();

		MockHttpSession session = (MockHttpSession) compareResult.getRequest().getSession(false);

		this.mockMvc.perform(get("/excel-compare").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("id=\"compareProgress\"")))
			.andExpect(content().string(containsString("data-progress-action=\"/excel-compare/compare/async\"")))
			.andExpect(content().string(containsString("data-progress-status=\"/excel-compare/progress/\"")))
			.andExpect(content().string(containsString("data-progress-skip")))
			.andExpect(content().string(containsString("id=\"compareProgressBar\"")))
			.andExpect(content().string(containsString("/js/compare-progress.js")));

		this.mockMvc.perform(get("/excel-compare/details/0").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("id=\"compareProgress\"")))
			.andExpect(content().string(containsString("/excel-compare/details/0/compare/async")))
			.andExpect(content().string(containsString("/js/compare-progress.js")));
	}

	@Test
	void progressScriptIsServed() throws Exception {
		this.mockMvc.perform(get("/js/compare-progress.js"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("compareProgress")));
	}

	@Test
	void shutdownScriptIsServed() throws Exception {
		this.mockMvc.perform(get("/js/app-shutdown.js"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("data-shutdown-form")))
			.andExpect(content().string(containsString("Stop the application?")));
	}

	@Test
	void asynchronousComparisonReportsProgressUntilTheResultIsStored() throws Exception {
		writeWorkbook(this.sourceFolder.resolve("sales.xlsx"), new Object[][] { { "Region" }, { "North" } });
		writeWorkbook(this.targetFolder.resolve("sales.xlsx"), new Object[][] { { "Region" }, { "South" } });

		MvcResult startResult = this.mockMvc
			.perform(post("/excel-compare/compare/async").param("sourceFolder", this.sourceFolder.toString())
				.param("targetFolder", this.targetFolder.toString()))
			.andExpect(status().isOk())
			.andReturn();
		String jobId = startResult.getResponse().getContentAsString()
			.replaceAll("(?s).*\"jobId\"\\s*:\\s*\"([^\"]+)\".*", "$1");
		assertThat(jobId).isNotBlank().doesNotContain("jobId");

		MockHttpSession session = new MockHttpSession();
		String progressBody = "";
		long deadline = System.currentTimeMillis() + 10_000;
		while (System.currentTimeMillis() < deadline) {
			progressBody = this.mockMvc.perform(get("/excel-compare/progress/" + jobId).session(session))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
			if (progressBody.contains("\"finished\":true")) {
				break;
			}
			Thread.sleep(50);
		}

		assertThat(progressBody).contains("\"percentage\":100", "\"redirectUrl\":\"/excel-compare?showResult=true\"");
		assertThat(session.getAttribute(ExcelCompareController.COMPARISON_SESSION_KEY))
			.isInstanceOf(FolderComparisonResult.class);
	}

	private Path writeWorkbook(Path file, Object[][] values) throws IOException {
		try (Workbook workbook = new XSSFWorkbook(); OutputStream outputStream = Files.newOutputStream(file)) {
			Sheet sheet = workbook.createSheet("Data");
			for (int rowIndex = 0; rowIndex < values.length; rowIndex++) {
				Row row = sheet.createRow(rowIndex);
				for (int columnIndex = 0; columnIndex < values[rowIndex].length; columnIndex++) {
					row.createCell(columnIndex).setCellValue(values[rowIndex][columnIndex].toString());
				}
			}
			workbook.write(outputStream);
		}
		return file;
	}

}
