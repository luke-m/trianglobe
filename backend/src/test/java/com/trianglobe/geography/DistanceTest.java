package com.trianglobe.geography;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistanceTest {

	@Test
	void rejectsNegativeDistance() {
		var ex = assertThrows(IllegalArgumentException.class, () -> new Distance(-0.1));
		assertTrue(ex.getMessage().contains("-0.1"), "message was: " + ex.getMessage());
	}

	@Test
	void comparesByLength() {
		assertTrue(new Distance(5).compareTo(new Distance(7)) < 0);
		assertTrue(new Distance(7).compareTo(new Distance(5)) > 0);
		assertEquals(0, new Distance(5).compareTo(new Distance(5)));
	}
}
