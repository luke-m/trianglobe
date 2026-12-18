package com.trianglobe.game;

/**
 * Something only a finished session may give out — the score, the reveal of
 * all targets — was asked for too early. The HTTP layer turns it into 409
 * Conflict (spec 002 AC 14).
 */
public class SessionNotFinishedException extends IllegalStateException {

	public SessionNotFinishedException(int guessesUsed) {
		super("session is not finished yet; " + guessesUsed + " of " + PlaySession.GUESS_BUDGET + " guesses used");
	}
}
