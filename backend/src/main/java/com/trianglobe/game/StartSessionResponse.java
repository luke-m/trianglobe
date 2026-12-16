package com.trianglobe.game;

/**
 * What a client learns when it starts or resumes today's session.
 *
 * <p>SERVER-AUTHORITATIVE: this type has no field that could carry a target
 * name, rank, id or coordinate — by construction, not by filtering. Adding a
 * field here is a spec change; the leak test pins the exact field set.
 */
record StartSessionResponse(
		long sessionId,
		String questionText,
		int guessBudget,
		int guessesRemaining,
		int targetCount,
		double bullseyeRadiusKm,
		boolean completed) {

	static StartSessionResponse from(StartSessionService.Started started) {
		return new StartSessionResponse(
				started.sessionId(),
				started.puzzle().questionText(),
				PlaySession.GUESS_BUDGET,
				started.session().guessesRemaining(),
				started.puzzle().targets().size(),
				started.puzzle().bullseyeRadiusKm(),
				started.session().isCompleted());
	}
}
