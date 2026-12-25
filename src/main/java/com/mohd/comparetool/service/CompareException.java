package com.mohd.comparetool.service;

/**
 * Thrown when a folder cannot be compared, for example because it does not exist or is not readable.
 */
public class CompareException extends RuntimeException {

	public CompareException(String message) {
		super(message);
	}

	public CompareException(String message, Throwable cause) {
		super(message, cause);
	}

}
