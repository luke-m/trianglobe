package com.trianglobe.game;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScoreTest {

	@Test
	void rejectsNegativePoints() {
		var ex = assertThrows(IllegalArgumentException.class, () -> new Score(-1));
		assertTrue(ex.getMessage().contains("-1"), "message was: " + ex.getMessage());
	}

	@Test
	void addsScores() {
		assertEquals(new Score(125), Score.FOUND_TARGET.plus(Score.UNUSED_GUESS_BONUS));
		assertEquals(Score.FOUND_TARGET, Score.FOUND_TARGET.plus(Score.ZERO));
	}

	@Test
	void multipliesForRepeatedAwards() {
		assertEquals(new Score(75), Score.UNUSED_GUESS_BONUS.times(3));
		assertEquals(Score.ZERO, Score.FOUND_TARGET.times(0));
	}

	@Test
	void maxPossibleSessionScoreIs575() {
		// documents SPEC §2: 5 targets found with 3 guesses to spare.
		// Deliberately couples to the tunable constants — changing them is a
		// conscious act (post-M2 playtest) and must update this line with it.
		Score max = Score.FOUND_TARGET.times(5).plus(Score.UNUSED_GUESS_BONUS.times(3));
		assertEquals(new Score(575), max);
	}
}
