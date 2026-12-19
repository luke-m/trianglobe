package com.trianglobe.geography;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Spec 006 AC 7 and the data contract between borders and M49. */
class AtlasTest {

	private static final Atlas ATLAS = Atlas.fromClasspath();

	@Test
	void placeOfAPointOnLand() {
		Place paris = ATLAS.placeOf(new GeoPoint(48.8566, 2.3522));

		assertThat(paris.country()).isEqualTo(new CountryCode("250"));
		assertThat(paris.region().name()).isEqualTo("Western Europe");
		assertThat(paris.continent().name()).isEqualTo("Europe");
	}

	@Test
	void aTapJustOffTheCoastCountsAsTheNearestCountry() {
		Place offDakar = ATLAS.placeOf(new GeoPoint(14.72, -17.65));

		assertThat(offDakar.country()).isEqualTo(new CountryCode("686"));
	}

	@Test
	void aTapFarOutAtSeaIsNowhere() {
		assertThat(ATLAS.placeOf(new GeoPoint(14.72, -18.6))).isEqualTo(Place.NOWHERE);
		assertThat(ATLAS.placeOf(new GeoPoint(0.0, -30.0))).isEqualTo(Place.NOWHERE);
	}

	@Test
	void inAStraitTheNearerCountryWins() {
		// Strait of Gibraltar: the first point lies close to Spain, the second
		// close to Morocco; both are at sea and within reach of both coasts.
		assertThat(ATLAS.placeOf(new GeoPoint(35.99, -5.62)).country()).isEqualTo(new CountryCode("724"));
		assertThat(ATLAS.placeOf(new GeoPoint(35.89, -5.62)).country()).isEqualTo(new CountryCode("504"));
	}

	@Test
	void aTapInAnUncodedFeatureHasRegionButNoCountry() {
		Place pristina = ATLAS.placeOf(new GeoPoint(42.6629, 21.1655));

		assertThat(pristina.country()).isNull();
		assertThat(pristina.region().name()).isEqualTo("Southern Europe");
	}

	@Test
	void everyCountryInTheBorderDataHasAPlace() {
		assertThat(ATLAS.countriesWithoutPlace()).isEmpty();
	}

	@Test
	void countryNamesAreTheOnesTheGlobeKnows() {
		assertThat(ATLAS.countryName(new CountryCode("643"))).isEqualTo("Russia");
	}
}
