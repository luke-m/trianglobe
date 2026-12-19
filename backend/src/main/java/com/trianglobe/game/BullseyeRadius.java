package com.trianglobe.game;

import com.trianglobe.geography.Distance;

/**
 * The hit zone around a target. Value object; SPEC §2 default is 50 km,
 * overridable per puzzle.
 */
public record BullseyeRadius(double km) {

	private static final double DEFAULT_KM = 50.0;

	public static final BullseyeRadius DEFAULT = new BullseyeRadius(DEFAULT_KM);

	public BullseyeRadius {
		if (km <= 0) {
			throw new IllegalArgumentException("radius must be positive: " + km);
		}
	}

	/** A tap at this distance counts as a hit; the boundary is inclusive. */
	public boolean contains(Distance distance) {
		return distance.km() <= km;
	}
}
