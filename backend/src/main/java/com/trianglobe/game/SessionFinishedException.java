package com.trianglobe.game;

/**
 * A guess arrived after the session ended (SPEC §2). Domain exception: the
 * HTTP layer turns it into 409 Conflict (spec 002 AC 8).
 */
public class SessionFinishedException extends IllegalStateException {

	public SessionFinishedException() {
		super("session is finished; no further guesses accepted");
	}
}
