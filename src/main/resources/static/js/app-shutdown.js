/*
 * Shutdown button of the site menu.
 *
 * A click opens a confirmation dialog (Cancel / Stop application). Only after the confirmation the script posts to the
 * actuator shutdown endpoint that runs on its own management server bound to 127.0.0.1 and then probes the application
 * until it stops answering, so the user gets a clear "the application is stopped" confirmation. Without JavaScript the
 * plain form post still stops the process.
 */
(function () {
	"use strict";

	var PROBE_DELAY_MS = 400;
	var PROBE_ATTEMPTS = 25;

	function onReady(callback) {
		if (document.readyState === "loading") {
			document.addEventListener("DOMContentLoaded", callback);
		}
		else {
			callback();
		}
	}

	function element(tagName, className, text) {
		var node = document.createElement(tagName);
		if (className) {
			node.className = className;
		}
		if (text) {
			node.textContent = text;
		}
		return node;
	}

	onReady(function () {
		var form = document.querySelector("form[data-shutdown-form]");
		if (!form) {
			return;
		}

		var confirmOverlay;
		var confirmCancelButton;
		var confirmAcceptButton;
		var returnFocus;

		var statusOverlay;
		var statusTitle;
		var statusNote;
		var statusError;
		var statusCloseButton;

		var busy = false;

		/* --- confirmation dialog ---------------------------------------------------------- */

		function buildConfirmDialog() {
			confirmOverlay = element("div", "progress-overlay");
			confirmOverlay.hidden = true;

			var dialog = element("div", "progress-dialog");
			dialog.setAttribute("role", "alertdialog");
			dialog.setAttribute("aria-modal", "true");
			dialog.setAttribute("aria-labelledby", "shutdownConfirmTitle");
			dialog.setAttribute("aria-describedby", "shutdownConfirmText");

			var icon = element("span", "confirm-dialog__icon", "!");
			icon.setAttribute("aria-hidden", "true");

			var title = element("h2", "confirm-dialog__title", "Stop the application?");
			title.id = "shutdownConfirmTitle";

			var text = element("p", "confirm-dialog__text",
				"The Compare Tools application will be shut down and this page will stop working.");
			text.id = "shutdownConfirmText";

			var hint = element("p", "confirm-dialog__hint",
				"Running comparisons are interrupted and the result stored in this browser session is lost."
					+ " Saved configurations are kept.");

			var actions = element("div", "confirm-actions");

			confirmCancelButton = element("button", "btn-secondary", "Cancel");
			confirmCancelButton.type = "button";
			confirmCancelButton.addEventListener("click", closeConfirm);

			confirmAcceptButton = element("button", "btn-danger", "Stop application");
			confirmAcceptButton.type = "button";
			confirmAcceptButton.addEventListener("click", confirmShutdown);

			actions.append(confirmCancelButton, confirmAcceptButton);
			dialog.append(icon, title, text, hint, actions);
			confirmOverlay.append(dialog);

			confirmOverlay.addEventListener("click", function (event) {
				if (event.target === confirmOverlay) {
					closeConfirm();
				}
			});
			confirmOverlay.addEventListener("keydown", function (event) {
				if (event.key === "Escape") {
					event.preventDefault();
					closeConfirm();
					return;
				}
				if (event.key === "Tab") {
					keepFocus(event);
				}
			});

			document.body.append(confirmOverlay);
		}

		function keepFocus(event) {
			if (event.shiftKey && document.activeElement === confirmCancelButton) {
				event.preventDefault();
				confirmAcceptButton.focus();
				return;
			}
			if (!event.shiftKey && document.activeElement === confirmAcceptButton) {
				event.preventDefault();
				confirmCancelButton.focus();
			}
		}

		function openConfirm() {
			if (!confirmOverlay) {
				buildConfirmDialog();
			}
			returnFocus = document.activeElement;
			confirmOverlay.hidden = false;
			confirmCancelButton.focus();
		}

		function closeConfirm() {
			if (!confirmOverlay) {
				return;
			}
			confirmOverlay.hidden = true;
			if (returnFocus && typeof returnFocus.focus === "function") {
				returnFocus.focus();
			}
			returnFocus = null;
		}

		function confirmShutdown() {
			closeConfirm();
			setBusy(true);
			stop(form.getAttribute("action"));
		}

		/* --- progress of the shutdown ----------------------------------------------------- */

		function buildStatusDialog() {
			statusOverlay = element("div", "progress-overlay");
			statusOverlay.setAttribute("role", "alertdialog");
			statusOverlay.setAttribute("aria-modal", "true");
			statusOverlay.setAttribute("aria-labelledby", "shutdownStatusTitle");

			var dialog = element("div", "progress-dialog");

			statusTitle = element("h2", "progress-dialog__title");
			statusTitle.id = "shutdownStatusTitle";

			statusNote = element("p", "progress-note");
			statusNote.setAttribute("aria-live", "polite");

			statusError = element("p", "alert alert--error");
			statusError.hidden = true;

			var actions = element("div", "progress-actions");

			statusCloseButton = element("button", "btn-secondary", "Close");
			statusCloseButton.type = "button";
			statusCloseButton.hidden = true;
			statusCloseButton.addEventListener("click", function () {
				statusOverlay.remove();
				statusOverlay = null;
				setBusy(false);
			});

			actions.append(statusCloseButton);
			dialog.append(element("p", "eyebrow", "Shutdown"), statusTitle, statusNote, statusError, actions);
			statusOverlay.append(dialog);
			document.body.append(statusOverlay);
		}

		function showStatus(title, message) {
			if (!statusOverlay) {
				buildStatusDialog();
			}
			statusTitle.textContent = title;
			statusNote.textContent = message;
			statusError.textContent = "";
			statusError.hidden = true;
			statusCloseButton.hidden = true;
		}

		function showStatusError(title, message, error) {
			showStatus(title, message);
			statusError.textContent = error;
			statusError.hidden = false;
			statusCloseButton.hidden = false;
			statusCloseButton.focus();
			setBusy(false);
		}

		function setBusy(state) {
			busy = state;
			var button = form.querySelector("button[type=submit]");
			if (state) {
				form.setAttribute("aria-busy", "true");
				if (button) {
					button.disabled = true;
				}
				return;
			}
			form.removeAttribute("aria-busy");
			if (button) {
				button.disabled = false;
			}
		}

		function stop(url) {
			showStatus("Shutting down\u2026", "The application is stopping. This may take a moment.");
			fetch(url, { method: "POST", mode: "no-cors", cache: "no-store" })
				.catch(function () {
					// The process can exit before the response arrives, which is exactly what we asked for.
				})
				.then(waitUntilStopped);
		}

		function waitUntilStopped() {
			var attempts = 0;
			function probe() {
				attempts += 1;
				fetch("/css/compare.css?probe=" + Date.now(), { cache: "no-store" })
					.then(function () {
						if (attempts >= PROBE_ATTEMPTS) {
							showStatusError("Still running", "The shutdown request was sent, but the application still answers.",
								"The shutdown endpoint is only reachable on the machine that runs the application"
									+ " (127.0.0.1, management port).");
							return;
						}
						window.setTimeout(probe, PROBE_DELAY_MS);
					})
					.catch(function () {
						showStatus("Application stopped",
							"The Compare Tools application has shut down. This window can be closed.");
					});
			}
			window.setTimeout(probe, PROBE_DELAY_MS);
		}

		form.addEventListener("submit", function (event) {
			event.preventDefault();
			if (busy || (confirmOverlay && !confirmOverlay.hidden)) {
				return;
			}
			openConfirm();
		});
	});
})();
