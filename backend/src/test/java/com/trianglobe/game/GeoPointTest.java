package com.trianglobe.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoPointTest {

	@Test
	void storesCoordinates() {
		GeoPoint berlin = new GeoPoint(52.52, 13.405);
		assertEquals(52.52, berlin.lat());
		assertEquals(13.405, berlin.lng());
	}

	@Test
	void isEqualByValueNotIdentity() {
		assertEquals(new GeoPoint(52.52, 13.405), new GeoPoint(52.52, 13.405));
	}

	@Test
	void acceptsTheExtremes() {
		// poles and antimeridian are valid places to tap
		assertDoesNotThrow(() -> new GeoPoint(90, 180));
		assertDoesNotThrow(() -> new GeoPoint(-90, -180));
	}

	@Test
	void rejectsOutOfRangeLatitude() {
		// the exception must name the offending value, not just occur
		var ex = assertThrows(IllegalArgumentException.class, () -> new GeoPoint(90.01, 0));
		assertTrue(ex.getMessage().contains("90.01"), "message was: " + ex.getMessage());
		assertThrows(IllegalArgumentException.class, () -> new GeoPoint(-90.01, 0));
	}

	@Test
	void rejectsOutOfRangeLongitude() {
		var ex = assertThrows(IllegalArgumentException.class, () -> new GeoPoint(0, 180.01));
		assertTrue(ex.getMessage().contains("180.01"), "message was: " + ex.getMessage());
		assertThrows(IllegalArgumentException.class, () -> new GeoPoint(0, -180.01));
	}
}
