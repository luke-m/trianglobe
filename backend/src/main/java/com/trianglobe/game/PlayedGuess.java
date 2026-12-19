package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Distance;

/**
 * A guess as the player experienced it, for redrawing the globe (spec 002
 * AC 16). A hit names only the target it found — a target that is found is
 * no longer secret — and a miss only its distance, so a history can be sent
 * to the client while the session is still running.
 */
public sealed interface PlayedGuess {

	int seq();

	GeoPoint point();

	record Hit(int seq, GeoPoint point, Target target) implements PlayedGuess {
	}

	record Miss(int seq, GeoPoint point, Distance toClosestUnfound) implements PlayedGuess {
	}
}
