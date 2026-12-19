package com.trianglobe.geography;

import java.util.regex.Pattern;

/**
 * A country as ISO 3166-1 numeric code, three digits with leading zeros
 * ("004" Afghanistan, "250" France). The border data and UN M49 both key
 * countries by it, so it is the one join between them. Value object.
 */
public record CountryCode(String value) {

	private static final Pattern THREE_DIGITS = Pattern.compile("[0-9]{3}");

	public CountryCode {
		if (value == null || !THREE_DIGITS.matcher(value).matches()) {
			throw new IllegalArgumentException("country code must be three digits: " + value);
		}
	}
}
