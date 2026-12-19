package com.trianglobe.game;

/**
 * How a final score is made up (SPEC §2, spec 006): points per found target,
 * partial points per unfound target whose country a miss landed in, and a
 * bonus per unused guess. Value object; the arithmetic lives here once, and
 * PlaySession.score() is just its total.
 */
public record ScoreBreakdown(int targetsFound, int targetsInRightCountry, int unusedGuesses) {

	public ScoreBreakdown {
		if (targetsFound < 0 || targetsInRightCountry < 0 || unusedGuesses < 0) {
			throw new IllegalArgumentException("counts cannot be negative: targets=" + targetsFound
					+ ", right country=" + targetsInRightCountry + ", unused=" + unusedGuesses);
		}
	}

	public Score forTargets() {
		return Score.FOUND_TARGET.times(targetsFound);
	}

	public Score forRightCountry() {
		return Score.COUNTRY_PARTIAL_POINTS.times(targetsInRightCountry);
	}

	public Score forUnusedGuesses() {
		return Score.UNUSED_GUESS_BONUS.times(unusedGuesses);
	}

	public Score total() {
		return forTargets().plus(forRightCountry()).plus(forUnusedGuesses());
	}
}
