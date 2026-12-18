package com.trianglobe.game;

/**
 * No session with this id belongs to the calling player — either it doesn't
 * exist or it is someone else's. Deliberately one exception for both cases
 * (spec 002 AC 10): the HTTP layer answers 404 either way, so session ids
 * can't be probed for existence.
 */
public class SessionNotFoundException extends RuntimeException {

	public SessionNotFoundException(long sessionId) {
		super("no session " + sessionId + " for this player");
	}
}
