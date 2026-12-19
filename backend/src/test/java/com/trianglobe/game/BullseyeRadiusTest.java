package com.trianglobe.game;

import com.trianglobe.geography.Distance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BullseyeRadiusTest {

	@Test
	void rejectsNonPositiveRadius() {
		assertThrows(IllegalArgumentException.class, () -> new BullseyeRadius(0));
		assertThrows(IllegalArgumentException.class, () -> new BullseyeRadius(-50));
	}

	@Test
	void tapExactlyOnTheEdgeIsAHit() {
		// boundary is inclusive: a generous game, and the rule is explicit
		// here instead of implicit in a comparison operator somewhere
		assertTrue(new BullseyeRadius(50).contains(new Distance(50.0)));
	}

	@Test
	void insideIsAHitOutsideIsNot() {
		BullseyeRadius radius = new BullseyeRadius(50);
		assertTrue(radius.contains(new Distance(49.9)));
		assertFalse(radius.contains(new Distance(50.1)));
	}

	@Test
	void defaultRadiusIs50Km() {
		// documents SPEC §2's default; per-puzzle override arrives via the
		// puzzle table's bullseye_radius_km column
		assertEquals(new BullseyeRadius(50), BullseyeRadius.DEFAULT);
	}
}
