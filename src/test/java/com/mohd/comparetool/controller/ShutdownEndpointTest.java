package com.mohd.comparetool.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies that the actuator shutdown endpoint is exposed and that it only accepts POST requests.
 * <p>
 * The endpoint is never called here on purpose: a POST would shut down the application context of the test run, so the
 * test only proves the exposure through the {@code 405} of a GET request.
 */
@SpringBootTest(properties = { "management.endpoints.web.exposure.include=health,shutdown",
		"management.endpoint.shutdown.access=unrestricted" })
@AutoConfigureMockMvc
class ShutdownEndpointTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void healthEndpointIsExposed() throws Exception {
		this.mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@Test
	void shutdownEndpointIsExposedButRejectsGetRequests() throws Exception {
		// A missing endpoint answers 404, a write operation answers 405 -- so this proves both exposure and safety.
		this.mockMvc.perform(get("/actuator/shutdown")).andExpect(status().isMethodNotAllowed());
	}

}
