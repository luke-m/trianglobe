package com.trianglobe.geography;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Point in country against the globe's own border file (ADR 005), including
 * the shapes that make hand-written point-in-polygon hard: multi-part
 * countries, the antimeridian and holes.
 */
class BordersTest {

	private static final Borders BORDERS = Borders.fromClasspath();

	private static String codeAt(double lat, double lng) {
		return BORDERS.featureAt(new GeoPoint(lat, lng))
				.map(feature -> feature.code() == null ? "uncoded:" + feature.name() : feature.code().value())
				.orElse("none");
	}

	@Test
	void findsTheCountryOfACity() {
		assertThat(codeAt(48.8566, 2.3522)).as("Paris").isEqualTo("250");
		assertThat(codeAt(12.6392, -8.0029)).as("Bamako").isEqualTo("466");
		assertThat(codeAt(5.36, -4.0083)).as("Abidjan").isEqualTo("384");
		assertThat(codeAt(55.7558, 37.6173)).as("Moscow").isEqualTo("643");
		assertThat(codeAt(-33.8688, 151.2093)).as("Sydney").isEqualTo("036");
	}

	@Test
	void russiaContinuesBeyondTheAntimeridian() {
		assertThat(codeAt(66.0, -172.0)).as("Chukotka, west of 180").isEqualTo("643");
	}

	@Test
	void aCountryInsideAHoleOfAnotherIsFound() {
		assertThat(codeAt(-29.3167, 27.4833)).as("Maseru, Lesotho inside South Africa").isEqualTo("426");
		assertThat(codeAt(-26.2041, 28.0473)).as("Johannesburg").isEqualTo("710");
	}

	@Test
	void featuresWithoutACodeAreFoundByName() {
		assertThat(codeAt(42.6629, 21.1655)).as("Pristina").isEqualTo("uncoded:Kosovo");
	}

	@Test
	void theOpenSeaIsNoCountry() {
		assertThat(codeAt(0.0, -30.0)).as("mid-Atlantic").isEqualTo("none");
	}

	@Test
	void antarcticaIsACountryAllTheWayToThePole() {
		// the ring winds around the pole on the sphere; on the plane the polar
		// cap must be added, or the interior below ~84°S would be "sea"
		assertThat(codeAt(-80.0, 0.0)).isEqualTo("010");
		assertThat(codeAt(-88.5, 120.0)).isEqualTo("010");
		assertThat(codeAt(-89.9, -45.0)).isEqualTo("010");
	}

	@Test
	void chukotkaAndTheRestOfRussiaAreOneCountry() {
		assertThat(codeAt(64.42, -173.23)).as("Provideniya").isEqualTo("643");
		assertThat(codeAt(65.0, 176.0)).as("inland Chukotka, east of 180").isEqualTo("643");
	}

	@Test
	void namesComeFromTheBorderData() {
		assertThat(BORDERS.nameOf(new CountryCode("643"))).contains("Russia");
		assertThat(BORDERS.nameOf(new CountryCode("686"))).contains("Senegal");
	}
}
