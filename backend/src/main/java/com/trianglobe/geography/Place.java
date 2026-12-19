package com.trianglobe.geography;

import java.util.Objects;

/**
 * Where a point lies, at the three levels the game's hints use (spec 006):
 * country, region, continent. Any of them can be absent — the open sea has
 * none, Kosovo has no country code but a region, Antarctica a country but no
 * region. Value object.
 *
 * <p>The same* methods are null-safe on purpose: two places that both have
 * no country do NOT share a country.
 */
public record Place(CountryCode country, Area region, Area continent) {

	/** A point in no country and no area: the open sea. */
	public static final Place NOWHERE = new Place(null, null, null);

	public boolean sameCountryAs(Place other) {
		return country != null && Objects.equals(country, other.country);
	}

	public boolean sameRegionAs(Place other) {
		return region != null && Objects.equals(region, other.region);
	}

	public boolean sameContinentAs(Place other) {
		return continent != null && Objects.equals(continent, other.continent);
	}
}
