package com.mohd.comparetool.controller;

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
			.andExpect(content().string(containsString("badge--match")))
			.andExpect(content().string(containsString("badge--mismatch")))
			.andExpect(content().string(containsString("/excel-compare/details/0")));

		this.mockMvc.perform(get("/excel-compare/details/0").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Cell differences")))
			.andExpect(content().string(containsString("North")))
			.andExpect(content().string(containsString("South")))
			.andExpect(content().string(containsString("Back to comparison")));
	}

	@Test
	void stylesheetIsServed() throws Exception {
		this.mockMvc.perform(get("/css/compare.css"))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString(".result-table")));
	}

	private void writeWorkbook(Path file, Object[][] values) throws IOException {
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
	}

}
