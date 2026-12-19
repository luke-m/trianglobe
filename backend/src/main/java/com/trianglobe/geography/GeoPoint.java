package com.trianglobe.geography;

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

	/** Mean Earth radius of the spherical model Haversine assumes. */
	private static final double EARTH_RADIUS_KM = 6371.0;

	/** Great-circle distance to another point (Haversine formula). */
	public Distance distanceTo(GeoPoint other) {
		double latDelta = other.lat - this.lat;
		double longDelta = other.lng - this.lng;
		double a = Math.pow(Math.sin(Math.toRadians(latDelta) / 2), 2)
				+ Math.cos(Math.toRadians(this.lat)) * Math.cos(Math.toRadians(other.lat)) * Math.pow(Math.sin(Math.toRadians(longDelta) / 2), 2);
		double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
		return new Distance(EARTH_RADIUS_KM * c);
	}
}
