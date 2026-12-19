package com.trianglobe.geography;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The one entry point to geography for the rest of the application (spec 006):
 * where a point lies (country, region, continent), and names and members of
 * areas. Knows nothing about the game.
 */
public final class Atlas {

	/**
	 * Spec 006 AC 7 (Q4): a tap at sea this close to land counts as the nearest
	 * country; further out it lies nowhere.
	 */
	public static final Distance COAST_TOLERANCE = new Distance(25.0);

	private final Borders borders;
	private final M49 m49;

	public Atlas(Borders borders, M49 m49) {
		this.borders = borders;
		this.m49 = m49;
	}

	public static Atlas fromClasspath() {
		return new Atlas(Borders.fromClasspath(), M49.fromClasspath());
	}

	/** Where a tap lies; Place.NOWHERE at open sea. */
	public Place placeOf(GeoPoint point) {
		return borders.featureAt(point)
				.or(() -> borders.nearestWithin(point, COAST_TOLERANCE))
				.map(this::placeOf)
				.orElse(Place.NOWHERE);
	}

	/** Where a country lies; a code neither M49 nor the supplement knows has no areas. */
	public Place placeOf(CountryCode code) {
		return m49.placeOf(code).orElse(new Place(code, null, null));
	}

	/** The country's name as the globe's border data spells it ("Russia"), else M49's. */
	public String countryName(CountryCode code) {
		return borders.nameOf(code).or(() -> m49.countryName(code)).orElse(code.value());
	}

	public Optional<Area> area(String code) {
		return m49.area(code);
	}

	public Set<CountryCode> members(String areaCode) {
		return m49.members(areaCode);
	}

	/** Border features the atlas cannot place in any area: must be none (data check). */
	public List<Borders.Feature> countriesWithoutPlace() {
		return borders.features().stream()
				.filter(feature -> feature.code() == null
						? m49.placeOfUncoded(feature.name()).isEmpty()
						: m49.placeOf(feature.code()).isEmpty())
				.toList();
	}

	private Place placeOf(Borders.Feature feature) {
		if (feature.code() == null) {
			return m49.placeOfUncoded(feature.name()).orElse(Place.NOWHERE);
		}
		return placeOf(feature.code());
	}
}
