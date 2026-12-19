package com.trianglobe.game;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Place;

/**
 * Spec 006 AC 1–6: a miss names the most specific area it shares with ANY
 * unfound target — country, region, continent — or is cold. One test per row
 * of the spec's example table.
 */
class PlaySessionHintTest {

	static final Target DAKAR = new Target(1L, "Dakar", new GeoPoint(14.7167, -17.4677), 1, Places.SENEGAL);
	static final Target ABIDJAN = new Target(2L, "Abidjan", new GeoPoint(5.36, -4.0083), 2, Places.COTE_DIVOIRE);
	static final Target PARIS = new Target(3L, "Paris", new GeoPoint(48.8566, 2.3522), 3, Places.FRANCE);

	/** Far from every target: whatever place we claim for it, it is a miss. */
	static final GeoPoint SOMEWHERE = new GeoPoint(-60.0, -120.0);

	private final PlaySession session = new PlaySession(List.of(DAKAR, ABIDJAN, PARIS), BullseyeRadius.DEFAULT);

	private Hint missIn(Place place) {
		GuessResult.Miss miss = (GuessResult.Miss) session.submitGuess(SOMEWHERE, place);
		return miss.hint();
	}

	@Test
	void aMissInTheCountryOfAnUnfoundTargetNamesTheCountry() {
		assertThat(missIn(Places.SENEGAL)).isEqualTo(new Hint(HintLevel.COUNTRY, "686"));
	}

	@Test
	void aMissInAnotherCountryOfTheRegionNamesTheRegion() {
		assertThat(missIn(Places.MALI)).isEqualTo(new Hint(HintLevel.REGION, "011"));
	}

	@Test
	void aMissInAnotherRegionOfTheContinentNamesTheContinent() {
		assertThat(missIn(Places.EGYPT)).isEqualTo(new Hint(HintLevel.CONTINENT, "002"));
	}

	@Test
	void aMissSharingNothingIsCold() {
		assertThat(missIn(Places.BRAZIL)).isEqualTo(Hint.COLD);
	}

	@Test
	void aMissAtSeaIsCold() {
		assertThat(missIn(Place.NOWHERE)).isEqualTo(Hint.COLD);
	}

	@Test
	void foundTargetsNoLongerProduceHints() {
		session.submitGuess(DAKAR.location(), Places.SENEGAL);

		// Dakar is found; Abidjan is still open in the same region
		assertThat(missIn(Places.SENEGAL)).isEqualTo(new Hint(HintLevel.REGION, "011"));
	}

	@Test
	void theMostSpecificLevelWinsAcrossDifferentTargets() {
		// France: country of Paris, but also Europe — country beats everything
		assertThat(missIn(Places.FRANCE)).isEqualTo(new Hint(HintLevel.COUNTRY, "250"));
	}

	@Test
	void aTapInsideTheBullseyeIsAHitWhateverCountryItLiesIn() {
		// a bullseye can cross a border: 20 km from Dakar, but claimed for Mali
		GuessResult result = session.submitGuess(new GeoPoint(14.80, -17.30), Places.MALI);

		assertThat(result).isInstanceOf(GuessResult.Hit.class);
	}

	@Test
	void aHintNamesAnAreaNeverATarget() {
		Hint hint = missIn(Places.SENEGAL);

		assertThat(hint.toString()).doesNotContain("Dakar", "14.7", "-17.4");
	}
}
