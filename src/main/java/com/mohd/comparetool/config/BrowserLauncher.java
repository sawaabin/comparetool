package com.mohd.comparetool.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.awt.Desktop;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.net.URI;

/**
 * Opens the application in the default browser as soon as the web server is ready.
 * <p>
 * The launcher is only active with {@code comparetool.open-browser=true}; the Windows desktop application built by
 * {@code generate-exe.sh} (jpackage) passes this system property to its bundled launcher. Running the jar, the thin jar
 * package or the GraalVM native executable therefore never opens a browser window on a server.
 */
@Component
@ConditionalOnProperty(name = BrowserLauncher.OPEN_BROWSER_PROPERTY, havingValue = "true")
public class BrowserLauncher {

	/**
	 * System property that enables the browser launcher; set by the jpackage build.
	 */
	public static final String OPEN_BROWSER_PROPERTY = "comparetool.open-browser";

	private static final Logger log = LoggerFactory.getLogger(BrowserLauncher.class);

	private final Environment environment;

	public BrowserLauncher(Environment environment) {
		this.environment = environment;
	}

	/**
	 * Opens the start page of the application once the embedded server accepts connections.
	 * @param event the ready event, which provides the actual web server port
	 */
	@EventListener(ApplicationReadyEvent.class)
	public void openBrowser(ApplicationReadyEvent event) {
		String url = applicationUrl(event);
		if (GraphicsEnvironment.isHeadless() || !Desktop.isDesktopSupported()) {
			log.info("Open Excel Compare in the browser: {}", url);
			return;
		}
		try {
			Desktop.getDesktop().browse(URI.create(url));
			log.info("Opened Excel Compare in the browser: {}", url);
		}
		catch (IOException | RuntimeException ex) {
			log.warn("Could not open the browser for {}: {}", url, ex.getMessage());
		}
	}

	/**
	 * Builds the URL of the running application. The port comes from the started web server, so a configured
	 * {@code server.port} is respected.
	 */
	private String applicationUrl(ApplicationReadyEvent event) {
		int port = (event.getApplicationContext() instanceof WebServerApplicationContext webContext)
				? webContext.getWebServer().getPort()
				: this.environment.getProperty("server.port", Integer.class, 8080);
		String contextPath = this.environment.getProperty("server.servlet.context-path", "");
		return "http://localhost:" + port + contextPath;
	}

}
