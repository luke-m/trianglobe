package com.trianglobe.game;

import com.trianglobe.geography.Place;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Distance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GuessTest {

	private static final GeoPoint ANYWHERE = new GeoPoint(52.52, 13.405);

	@Test
	void aHitRecordsTheMatchedTargetAndNoDistance() {
		assertDoesNotThrow(() -> new Guess(1, ANYWHERE, 42L, null, null, null));
	}

	@Test
	void aMissRecordsTheDistanceAndNoTarget() {
		assertDoesNotThrow(() -> new Guess(1, ANYWHERE, null, new Distance(250), Hint.COLD, null));
	}

	@Test
	void rejectsBothTargetAndDistance() {
		// the Java twin of V3's guess_hit_xor_miss check constraint
		assertThrows(IllegalArgumentException.class,
				() -> new Guess(1, ANYWHERE, 42L, new Distance(250), null, null));
	}

	@Test
	void rejectsNeitherTargetNorDistance() {
		assertThrows(IllegalArgumentException.class,
				() -> new Guess(1, ANYWHERE, null, null, Hint.COLD, null));
	}

	@Test
	void rejectsNonPositiveSequenceNumbers() {
		assertThrows(IllegalArgumentException.class,
				() -> new Guess(0, ANYWHERE, 42L, null, null, null));
	}
}
