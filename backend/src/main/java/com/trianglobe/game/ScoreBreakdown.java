package com.trianglobe.game;

/**
 * How a final score is made up (SPEC §2): points per found target plus a
 * bonus per unused guess. Value object; the arithmetic lives here once, and
 * PlaySession.score() is just its total.
 */
public record ScoreBreakdown(int targetsFound, int unusedGuesses) {

	public ScoreBreakdown {
		if (targetsFound < 0 || unusedGuesses < 0) {
			throw new IllegalArgumentException(
					"counts cannot be negative: targets=" + targetsFound + ", unused=" + unusedGuesses);
		}
	}

	public Score forTargets() {
		return Score.FOUND_TARGET.times(targetsFound);
	}

	public Score forUnusedGuesses() {
		return Score.UNUSED_GUESS_BONUS.times(unusedGuesses);
	}

	public Score total() {
		return forTargets().plus(forUnusedGuesses());
	}
}
