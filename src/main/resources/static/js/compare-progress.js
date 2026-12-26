/*
 * Progress popup of the comparison forms.
 *
 * A form that carries data-progress-action is posted with fetch() instead of a full page reload. The response holds the
 * id of a background job; the script then polls data-progress-status until the comparison has finished and the bar shows
 * the file that is currently compared together with the percentage of completion. Without JavaScript the forms still
 * submit synchronously, so the tool remains usable without this script.
 */
(function () {
	"use strict";

	var POLL_DELAY_MS = 250;
	var MAX_POLL_FAILURES = 20;
	var MIN_VISIBLE_MS = 800;
	var FINISHED_VISIBLE_MS = 450;

	function onReady(callback) {
		if (document.readyState === "loading") {
			document.addEventListener("DOMContentLoaded", callback);
		}
		else {
			callback();
		}
	}

	/**
	 * Brings the result table into view after the progress popup redirected to the comparison page and removes the
	 * helper flag from the address bar again.
	 */
	function focusResult() {
		var url = new URL(window.location.href);
		if (url.searchParams.get("showResult") !== "true") {
			return;
		}
		url.searchParams.delete("showResult");
		window.history.replaceState(null, "", url.pathname + (url.search === "?" ? "" : url.search) + url.hash);
		var result = document.getElementById("comparison-result");
		if (!result) {
			return;
		}
		window.setTimeout(function () {
			result.scrollIntoView({ behavior: "smooth", block: "start" });
		}, 120);
	}

	onReady(function () {
		focusResult();

		var overlay = document.getElementById("compareProgress");
		if (!overlay) {
			return;
		}

		var title = document.getElementById("compareProgressTitle");
		var track = document.getElementById("compareProgressTrack");
		var bar = document.getElementById("compareProgressBar");
		var percentLabel = document.getElementById("compareProgressPercent");
		var fileLabel = document.getElementById("compareProgressFile");
		var noteLabel = document.getElementById("compareProgressNote");
		var errorBox = document.getElementById("compareProgressError");
		var closeButton = document.getElementById("compareProgressClose");

		var forms = document.querySelectorAll("form[data-progress-action]");
		var pollFailures = 0;
		var shownAt = 0;

		function setBar(percentage) {
			var value = Math.max(0, Math.min(100, percentage));
			bar.style.width = value + "%";
			if (track) {
				track.setAttribute("aria-valuenow", String(value));
			}
			percentLabel.textContent = value + "%";
		}

		function releaseForms() {
			for (var index = 0; index < forms.length; index++) {
				forms[index].removeAttribute("data-progress-busy");
			}
		}

		function show(dialogTitle) {
			pollFailures = 0;
			shownAt = Date.now();
			title.textContent = dialogTitle;
			errorBox.textContent = "";
			errorBox.hidden = true;
			closeButton.hidden = true;
			fileLabel.textContent = "Preparing the list of files\u2026";
			noteLabel.textContent = "";
			setBar(0);
			overlay.hidden = false;
		}

		function hide() {
			overlay.hidden = true;
			releaseForms();
		}

		function showError(message) {
			errorBox.textContent = message;
			errorBox.hidden = false;
			closeButton.hidden = false;
			noteLabel.textContent = "The comparison was stopped.";
			releaseForms();
		}

		function update(progress) {
			setBar(progress.percentage);
			if (progress.currentFileName) {
				fileLabel.textContent = progress.currentFileName;
			}
			if (progress.totalFiles > 0) {
				noteLabel.textContent = progress.completedFiles + " of " + progress.totalFiles + " files compared";
			}
		}

		/**
		 * Shows the completed state and opens the result page, but not before the popup was visible long enough to be
		 * read - a comparison of two small workbooks can otherwise finish before the popup was even noticed.
		 */
		function openResult(redirectUrl, progress) {
			setBar(100);
			noteLabel.textContent = (progress.totalFiles > 0)
				? progress.completedFiles + " of " + progress.totalFiles + " files compared \u00b7 opening the result\u2026"
				: "Comparison finished \u00b7 opening the result\u2026";
			var remaining = Math.max(FINISHED_VISIBLE_MS, MIN_VISIBLE_MS - (Date.now() - shownAt));
			window.setTimeout(function () {
				window.location.href = redirectUrl;
			}, remaining);
		}

		function poll(statusUrl) {
			fetch(statusUrl, { headers: { Accept: "application/json" } })
				.then(function (response) {
					if (!response.ok) {
						throw new Error("status " + response.status);
					}
					return response.json();
				})
				.then(function (progress) {
					pollFailures = 0;
					update(progress);
					if (progress.errorMessage) {
						showError(progress.errorMessage);
						return;
					}
					if (progress.finished) {
						if (progress.redirectUrl) {
							openResult(progress.redirectUrl, progress);
						}
						else {
							showError("The comparison finished without a result.");
						}
						return;
					}
					window.setTimeout(function () {
						poll(statusUrl);
					}, POLL_DELAY_MS);
				})
				.catch(function () {
					pollFailures += 1;
					if (pollFailures > MAX_POLL_FAILURES) {
						showError("The progress of the comparison could not be retrieved.");
						return;
					}
					window.setTimeout(function () {
						poll(statusUrl);
					}, POLL_DELAY_MS * 2);
				});
		}

		function start(form) {
			var action = form.getAttribute("data-progress-action");
			var status = form.getAttribute("data-progress-status");
			show(form.getAttribute("data-progress-title") || "Comparing files");
			fetch(action, {
				method: "POST",
				body: new FormData(form),
				headers: { Accept: "application/json" }
			})
				.then(function (response) {
					return response.json()
						.then(function (body) {
							return { successful: response.ok, body: body };
						});
				})
				.then(function (result) {
					if (!result.successful || !result.body || !result.body.jobId) {
						showError((result.body && result.body.errorMessage) ? result.body.errorMessage
							: "The comparison could not be started.");
						return;
					}
					poll(status + encodeURIComponent(result.body.jobId));
				})
				.catch(function () {
					showError("The comparison could not be started.");
				});
		}

		function register(form) {
			form.addEventListener("submit", function (event) {
				if (form.getAttribute("data-progress-busy") === "true") {
					event.preventDefault();
					return;
				}
				if (event.submitter && event.submitter.hasAttribute("data-progress-skip")) {
					return;
				}
				event.preventDefault();
				form.setAttribute("data-progress-busy", "true");
				start(form);
			});
		}

		for (var index = 0; index < forms.length; index++) {
			register(forms[index]);
		}

		closeButton.addEventListener("click", hide);
	});
})();
