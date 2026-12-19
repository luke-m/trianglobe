package com.trianglobe.game;

import com.trianglobe.geography.Distance;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * What a client learns from one guess (spec 002 AC 1–3).
 *
 * <p>SERVER-AUTHORITATIVE: a HIT names only the target this guess just found;
 * a MISS carries only a distance. Fields that don't apply to the outcome are
 * left out of the JSON. The endpoint test pins the exact field set per
 * outcome — a new field here is a spec change.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record GuessResponse(
		Outcome result,
		int seq,
		String targetName,
		Integer rank,
		Integer points,
		Long distanceKm,
		int guessesRemaining,
		boolean completed) {

	enum Outcome { HIT, MISS }

	static GuessResponse from(GuessService.Guessed guessed) {
		return switch (guessed.result()) {
			case GuessResult.Hit hit -> new GuessResponse(Outcome.HIT, hit.seq(),
					hit.target().name(), hit.target().rank(), hit.points().points(), null,
					hit.guessesRemaining(), guessed.completed());
			case GuessResult.Miss miss -> new GuessResponse(Outcome.MISS, miss.seq(),
					null, null, null, wholeKm(miss.toClosestUnfound()),
					miss.guessesRemaining(), guessed.completed());
		};
	}

	/** Spec 002 Q8: shown in whole km, stored exactly. */
	static long wholeKm(Distance distance) {
		return Math.round(distance.km());
	}
}
