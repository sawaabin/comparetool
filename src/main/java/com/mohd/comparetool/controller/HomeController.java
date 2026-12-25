package com.mohd.comparetool.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Serves the pages of the Compare Tools website: the homepage, the about page and the tools overview.
 */
@Controller
public class HomeController {

	@GetMapping("/")
	public String home() {
		return "home";
	}

	@GetMapping("/about")
	public String about() {
		return "about";
	}

	@GetMapping("/tools")
	public String tools() {
		return "tools";
	}

}
