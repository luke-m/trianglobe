package com.trianglobe.geography;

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

	// --- great-circle distance (Haversine, spherical Earth R = 6371 km) ---

	@Test
	void distanceBetweenKnownCityPairs() {
		GeoPoint berlin = new GeoPoint(52.52, 13.405);
		GeoPoint paris = new GeoPoint(48.8566, 2.3522);
		GeoPoint london = new GeoPoint(51.5074, -0.1278);
		GeoPoint newYork = new GeoPoint(40.7128, -74.0060);

		assertEquals(877.5, berlin.distanceTo(paris).km(), 2.0);
		assertEquals(5570.0, london.distanceTo(newYork).km(), 10.0);
	}

	@Test
	void distanceToItselfIsZero() {
		GeoPoint berlin = new GeoPoint(52.52, 13.405);
		assertEquals(0.0, berlin.distanceTo(berlin).km(), 1e-9);
	}

	@Test
	void distanceIsSymmetric() {
		GeoPoint berlin = new GeoPoint(52.52, 13.405);
		GeoPoint paris = new GeoPoint(48.8566, 2.3522);
		assertEquals(berlin.distanceTo(paris).km(), paris.distanceTo(berlin).km(), 1e-9);
	}

	@Test
	void antimeridianNeighborsAreCloseNotWorldApart() {
		// 0.2 degrees apart across the date line: ~22 km, NOT ~40000 km
		GeoPoint west = new GeoPoint(0, 179.9);
		GeoPoint east = new GeoPoint(0, -179.9);
		assertEquals(22.24, west.distanceTo(east).km(), 0.05);
	}

	@Test
	void allLongitudesAtThePoleAreTheSamePlace() {
		assertEquals(0.0, new GeoPoint(90, 0).distanceTo(new GeoPoint(90, 180)).km(), 1e-9);
	}

	@Test
	void poleToEquatorIsAQuarterCircumference() {
		assertEquals(10007.5, new GeoPoint(90, 0).distanceTo(new GeoPoint(0, 0)).km(), 2.0);
	}
}
