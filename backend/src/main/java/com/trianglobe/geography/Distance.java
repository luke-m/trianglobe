package com.trianglobe.geography;

/**
 * A non-negative great-circle distance. Value object; comparable so the
 * domain can ask for "the closest unfound target" without unwrapping km.
 */
public record Distance(double km) implements Comparable<Distance> {

	public Distance {
		if (km < 0) {
			throw new IllegalArgumentException("distance cannot be negative: " + km);
		}
	}

	@Override
	public int compareTo(Distance other) {
		return Double.compare(km, other.km);
	}
}
