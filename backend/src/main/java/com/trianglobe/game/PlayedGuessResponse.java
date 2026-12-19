package com.trianglobe.game;

import com.trianglobe.geography.Atlas;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * One earlier guess as the client redraws it: where the tap was and what it
 * did. A HIT names only the target it found, a MISS carries only its hint
 * — safe to send while the session is still running (spec 002 AC 16).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record PlayedGuessResponse(
		int seq,
		double lat,
		double lng,
		GuessResponse.Outcome result,
		String targetName,
		Integer rank,
		HintResponse hint) {

	static PlayedGuessResponse from(PlayedGuess guess, Atlas atlas) {
		return switch (guess) {
			case PlayedGuess.Hit hit -> new PlayedGuessResponse(hit.seq(), hit.point().lat(), hit.point().lng(),
					GuessResponse.Outcome.HIT, hit.target().name(), hit.target().rank(), null);
			case PlayedGuess.Miss miss -> new PlayedGuessResponse(miss.seq(), miss.point().lat(), miss.point().lng(),
					GuessResponse.Outcome.MISS, null, null, HintResponse.from(miss.hint(), atlas));
		};
	}
}
