package com.trianglobe.game;

/**
 * A point on the globe in decimal degrees. Value object: immutable, equal by
 * coordinates. Invariant: a GeoPoint that exists is always in range — code
 * holding one never needs to re-validate it.
 */
public record GeoPoint(double lat, double lng) {

	public GeoPoint {
		if (Math.abs(lat) > 90) {
			throw new IllegalArgumentException("latitude out of range: " + lat);
		}
		if (Math.abs(lng) > 180) {
			throw new IllegalArgumentException("longitude out of range: " + lng);
		}
	}
}
