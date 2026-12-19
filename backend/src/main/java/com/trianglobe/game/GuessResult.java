package com.trianglobe.game;

import com.trianglobe.geography.Distance;

/**
 * Outcome of one submitted guess — a closed Hit/Miss union, the Java twin of
 * the guess table's hit-XOR-miss check constraint. A miss reveals only the
 * distance to the closest unfound target: no direction, no identity
 * (server-authoritative, SPEC §2).
 */
public sealed interface GuessResult {

	/** Number of the guess this result belongs to (1-based, = stored seq). */
	int seq();

	/** Tap landed inside the bullseye: the target is revealed with its rank. */
	record Hit(int seq, Target target, Score points, int guessesRemaining) implements GuessResult {
	}

	/** Tap missed every unfound target. */
	record Miss(int seq, Distance toClosestUnfound, int guessesRemaining) implements GuessResult {
	}
}
