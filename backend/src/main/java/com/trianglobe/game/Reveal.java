package com.trianglobe.game;

import java.util.List;

/**
 * Everything about a finished session (spec 002 AC 13): every target, found
 * or not, every guess, and the score breakdown. Only PlaySession.reveal()
 * creates one, and only once the session is finished.
 */
public record Reveal(List<RevealedTarget> targets, List<PlayedGuess> guesses, ScoreBreakdown score) {

	public Reveal {
		targets = List.copyOf(targets);
		guesses = List.copyOf(guesses);
	}

	/** A target with the number of the guess that found it; null if never found. */
	public record RevealedTarget(Target target, Integer foundByGuess) {

		public boolean isFound() {
			return foundByGuess != null;
		}
	}
}
