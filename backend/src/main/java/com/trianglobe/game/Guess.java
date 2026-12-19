package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Distance;

/**
 * One tap a player made, as remembered by the session (seq gives replay
 * order). Exactly one of matchedTargetId / distanceToClosestUnfound is set:
 * a guess is a hit or a miss, same rule the guess table enforces with its
 * hit-XOR-miss check constraint.
 */
public record Guess(int seq, GeoPoint point, Long matchedTargetId, Distance distanceToClosestUnfound) {

	public Guess {
		if (seq < 1) {
			throw new IllegalArgumentException("guess seq must be positive: " + seq);
		}
		if ((matchedTargetId == null) == (distanceToClosestUnfound == null)) {
			throw new IllegalArgumentException(
					"a guess is a hit (matched target) XOR a miss (distance feedback), got target="
							+ matchedTargetId + ", distance=" + distanceToClosestUnfound);
		}
	}

	public boolean isHit() {
		return matchedTargetId != null;
	}
}
