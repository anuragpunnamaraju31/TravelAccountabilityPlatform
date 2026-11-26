package com.travelaccountability.backend.common;

/** Thrown when two monetary amounts in different currencies would be combined or compared. */
public class CurrencyMismatchException extends RuntimeException {

	public CurrencyMismatchException(String expected, String actual) {
		super("Currency mismatch: expected " + expected + " but got " + actual);
	}
}
