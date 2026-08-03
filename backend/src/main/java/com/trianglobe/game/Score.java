package com.trianglobe.game;

/**
 * Points awarded during a session. Value object; the scoring constants
 * (SPEC §2, tunable after the M2 playtest) live here and nowhere else.
 */
public record Score(int points) {

	public static final Score ZERO = new Score(0);
	public static final Score FOUND_TARGET = new Score(100);
	public static final Score UNUSED_GUESS_BONUS = new Score(25);

	public Score {
		if (points < 0) {
			throw new IllegalArgumentException("score cannot be negative: " + points);
		}
	}

	public Score plus(Score other) {
		return new Score(points + other.points);
	}

	public Score times(int factor) {
		return new Score(points * factor);
	}
}
