package com.trianglobe.geography;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Spec 006: region = most specific M49 subdivision, continent = M49 region (Q2). */
class M49Test {

	private static final M49 M49_TABLE = M49.fromClasspath();

	@Test
	void senegalIsInWesternAfricaInAfrica() {
		Place place = M49_TABLE.placeOf(new CountryCode("686")).orElseThrow();

		assertThat(place.country()).isEqualTo(new CountryCode("686"));
		assertThat(place.region()).isEqualTo(new Area("011", "Western Africa"));
		assertThat(place.continent()).isEqualTo(new Area("002", "Africa"));
	}

	@Test
	void franceIsInWesternEuropeInEurope() {
		Place place = M49_TABLE.placeOf(new CountryCode("250")).orElseThrow();

		assertThat(place.region()).isEqualTo(new Area("155", "Western Europe"));
		assertThat(place.continent()).isEqualTo(new Area("150", "Europe"));
	}

	@Test
	void mexicoIsInCentralAmericaInTheAmericas() {
		Place place = M49_TABLE.placeOf(new CountryCode("484")).orElseThrow();

		assertThat(place.region()).isEqualTo(new Area("013", "Central America"));
		assertThat(place.continent()).isEqualTo(new Area("019", "Americas"));
	}

	@Test
	void taiwanComesFromTheSupplementAsEasternAsia() {
		Place place = M49_TABLE.placeOf(new CountryCode("158")).orElseThrow();

		assertThat(place.region()).isEqualTo(new Area("030", "Eastern Asia"));
		assertThat(place.continent()).isEqualTo(new Area("142", "Asia"));
	}

	@Test
	void kosovoHasNoCountryButARegionAndContinent() {
		Place place = M49_TABLE.placeOfUncoded("Kosovo").orElseThrow();

		assertThat(place.country()).isNull();
		assertThat(place.region()).isEqualTo(new Area("039", "Southern Europe"));
		assertThat(place.continent()).isEqualTo(new Area("150", "Europe"));
	}

	@Test
	void antarcticaIsACountryWithoutRegionOrContinent() {
		Place place = M49_TABLE.placeOf(new CountryCode("010")).orElseThrow();

		assertThat(place.country()).isEqualTo(new CountryCode("010"));
		assertThat(place.region()).isNull();
		assertThat(place.continent()).isNull();
	}

	@Test
	void anAreaKnowsItsMemberCountries() {
		assertThat(M49_TABLE.members("011"))
				.contains(new CountryCode("686"), new CountryCode("384"), new CountryCode("466"))
				.doesNotContain(new CountryCode("250"));
		assertThat(M49_TABLE.members("030")).contains(new CountryCode("158"));
		assertThat(M49_TABLE.members("002")).contains(new CountryCode("686"), new CountryCode("818"));
	}

	@Test
	void unknownCodesHaveNoPlace() {
		assertThat(M49_TABLE.placeOf(new CountryCode("999"))).isEmpty();
		assertThat(M49_TABLE.placeOfUncoded("Atlantis")).isEmpty();
	}
}
