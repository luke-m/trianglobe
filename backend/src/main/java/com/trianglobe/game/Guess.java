package com.trianglobe.game;

import com.trianglobe.geography.CountryCode;
import com.trianglobe.geography.Distance;
import com.trianglobe.geography.GeoPoint;

/**
 * One tap a player made, as remembered by the session (seq gives replay
 * order). A guess is a hit (matchedTargetId) XOR a miss (distance and hint),
 * the same rule the guess table enforces with its check constraints.
 *
 * <p>tapCountry: the country the tap landed in, null at open sea (spec 006);
 * partial points are computed from it. The distance is stored but never sent
 * to the client any more (spec 006 AC 11).
 */
public record Guess(int seq, GeoPoint point, Long matchedTargetId, Distance distanceToClosestUnfound, Hint hint,
		CountryCode tapCountry) {

	public Guess {
		if (seq < 1) {
			throw new IllegalArgumentException("guess seq must be positive: " + seq);
		}
		if ((matchedTargetId == null) == (distanceToClosestUnfound == null)) {
			throw new IllegalArgumentException(
					"a guess is a hit (matched target) XOR a miss (distance feedback), got target="
							+ matchedTargetId + ", distance=" + distanceToClosestUnfound);
		}
		if ((matchedTargetId == null) != (hint != null)) {
			throw new IllegalArgumentException("a miss has a hint and a hit has none, got target="
					+ matchedTargetId + ", hint=" + hint);
		}
	}

	public boolean isHit() {
		return matchedTargetId != null;
	}
}
