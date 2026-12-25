package com.mohd.comparetool.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Sends visitors of the application root to the Excel Compare page.
 */
@Controller
public class HomeController {

	@GetMapping("/")
	public String home() {
		return "redirect:/excel-compare";
	}

}
