package com.trianglobe.game;

import com.trianglobe.geography.Atlas;

import java.util.List;

/**
 * What a client learns when it starts or resumes today's session.
 *
 * <p>SERVER-AUTHORITATIVE: no field carries data about an unfound target —
 * by construction, not by filtering. The only target data at all is in
 * guesses (spec 002 AC 16, for redrawing after a reload): the name and rank
 * of targets this player already found, nothing else (PlayedGuessResponse).
 * Adding a field here is a spec change; the leak test pins the exact field set.
 */
record StartSessionResponse(
		long sessionId,
		String questionText,
		int guessBudget,
		int guessesRemaining,
		int targetCount,
		double bullseyeRadiusKm,
		boolean completed,
		List<PlayedGuessResponse> guesses) {

	static StartSessionResponse from(StartSessionService.Started started, Atlas atlas) {
		return new StartSessionResponse(
				started.sessionId(),
				started.puzzle().questionText(),
				PlaySession.GUESS_BUDGET,
				started.session().guessesRemaining(),
				started.puzzle().targets().size(),
				started.puzzle().bullseyeRadiusKm(),
				started.session().isCompleted(),
				started.session().history().stream().map(guess -> PlayedGuessResponse.from(guess, atlas)).toList());
	}
}
