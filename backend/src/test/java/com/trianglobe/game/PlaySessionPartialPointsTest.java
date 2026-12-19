package com.trianglobe.game;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Place;

/**
 * Spec 006 AC 18–20 (Q11–Q13): an unfound target in whose country the player
 * made at least one miss scores partial points; the order of play does not
 * matter, and the maximum stays 575.
 */
class PlaySessionPartialPointsTest {

	private static final Target PARIS = new Target(1L, "Paris", new GeoPoint(48.8566, 2.3522), 1, Places.FRANCE);
	private static final Target LYON = new Target(2L, "Lyon", new GeoPoint(45.764, 4.8357), 2, Places.FRANCE);
	private static final Target DAKAR = new Target(3L, "Dakar", new GeoPoint(14.7167, -17.4677), 3, Places.SENEGAL);

	private static final GeoPoint FAR_AWAY = new GeoPoint(-60.0, -120.0);

	private static void spendRemainingGuesses(PlaySession session) {
		while (!session.isCompleted()) {
			session.submitGuess(FAR_AWAY, Place.NOWHERE);
		}
	}

	@Test
	void aMissInTheCountryOfAnUnfoundTargetEarnsPartialPoints() {
		PlaySession session = new PlaySession(List.of(PARIS, DAKAR), BullseyeRadius.DEFAULT);
		session.submitGuess(FAR_AWAY, Places.FRANCE);
		spendRemainingGuesses(session);

		ScoreBreakdown score = session.scoreBreakdown();
		assertThat(score.targetsInRightCountry()).isEqualTo(1);
		assertThat(score.forRightCountry()).isEqualTo(Score.COUNTRY_PARTIAL_POINTS);
		assertThat(score.total()).isEqualTo(new Score(25));
		assertThat(session.reveal().targets())
				.extracting(t -> t.target().name() + ":" + t.rightCountry())
				.containsExactly("Paris:true", "Dakar:false");
	}

	@Test
	void severalMissesInTheSameCountryCountOnce() {
		PlaySession session = new PlaySession(List.of(PARIS, DAKAR), BullseyeRadius.DEFAULT);
		session.submitGuess(FAR_AWAY, Places.FRANCE);
		session.submitGuess(FAR_AWAY, Places.FRANCE);
		spendRemainingGuesses(session);

		assertThat(session.scoreBreakdown().targetsInRightCountry()).isEqualTo(1);
	}

	@Test
	void oneMissCreditsEveryUnfoundTargetInThatCountry() {
		PlaySession session = new PlaySession(List.of(PARIS, LYON, DAKAR), BullseyeRadius.DEFAULT);
		session.submitGuess(FAR_AWAY, Places.FRANCE);
		spendRemainingGuesses(session);

		assertThat(session.scoreBreakdown().targetsInRightCountry()).isEqualTo(2);
	}

	@Test
	void aFoundTargetGetsNoPartialPoints() {
		PlaySession session = new PlaySession(List.of(PARIS, DAKAR), BullseyeRadius.DEFAULT);
		session.submitGuess(FAR_AWAY, Places.FRANCE);
		session.submitGuess(PARIS.location(), Places.FRANCE);
		spendRemainingGuesses(session);

		assertThat(session.scoreBreakdown().targetsInRightCountry()).isZero();
		assertThat(session.scoreBreakdown().total()).isEqualTo(Score.FOUND_TARGET);
	}

	@Test
	void theMissCountsWhicheverTargetItsHintPointedAt() {
		// Q13: the miss in France happened while both French cities were open;
		// Paris is found later, Lyon stays unfound and still earns the points
		PlaySession session = new PlaySession(List.of(PARIS, LYON, DAKAR), BullseyeRadius.DEFAULT);
		session.submitGuess(FAR_AWAY, Places.FRANCE);
		session.submitGuess(PARIS.location(), Places.FRANCE);
		spendRemainingGuesses(session);

		assertThat(session.scoreBreakdown().targetsInRightCountry()).isEqualTo(1);
		assertThat(session.reveal().targets())
				.filteredOn(t -> t.target().name().equals("Lyon"))
				.singleElement()
				.satisfies(lyon -> assertThat(lyon.rightCountry()).isTrue());
	}

	@Test
	void onlyMissesCountNotHits() {
		PlaySession session = new PlaySession(List.of(PARIS, LYON), BullseyeRadius.DEFAULT);
		session.submitGuess(PARIS.location(), Places.FRANCE);
		spendRemainingGuesses(session);

		assertThat(session.scoreBreakdown().targetsInRightCountry()).isZero();
	}

	@Test
	void theMaximumStays575() {
		List<Target> five = List.of(
				new Target(1L, "A", new GeoPoint(0, 0), 1, Places.FRANCE),
				new Target(2L, "B", new GeoPoint(0, 10), 2, Places.FRANCE),
				new Target(3L, "C", new GeoPoint(0, 20), 3, Places.FRANCE),
				new Target(4L, "D", new GeoPoint(0, 30), 4, Places.FRANCE),
				new Target(5L, "E", new GeoPoint(0, 40), 5, Places.FRANCE));
		PlaySession session = new PlaySession(five, BullseyeRadius.DEFAULT);
		for (Target target : five) {
			session.submitGuess(target.location(), Places.FRANCE);
		}

		assertThat(session.score()).isEqualTo(new Score(575));
	}
}
