package com.mohd.comparetool.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Exposes the local address of the actuator shutdown endpoint to every page.
 * <p>
 * The shutdown endpoint runs on a separate management server that is bound to {@code 127.0.0.1}, so the menu button has
 * to post to that address instead of the application's own port. Keeping the address in one place means the configured
 * management port is used instead of a value hard-coded in the template.
 */
@ControllerAdvice
public class ShutdownLinkAdvice {

	private static final String LOOPBACK_ADDRESS = "127.0.0.1";

	static final String SHUTDOWN_URL_ATTRIBUTE = "shutdownUrl";

	private final String shutdownUrl;

	public ShutdownLinkAdvice(@Value("${management.server.port:8081}") int managementPort) {
		this.shutdownUrl = "http://" + LOOPBACK_ADDRESS + ":" + managementPort + "/actuator/shutdown";
	}

	@ModelAttribute(SHUTDOWN_URL_ATTRIBUTE)
	public String getShutdownUrl() {
		return this.shutdownUrl;
	}

}
