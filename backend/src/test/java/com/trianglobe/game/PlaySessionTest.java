package com.trianglobe.game;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class PlaySessionTest {

	// a real puzzle shape: 5 ranked targets, default 50 km bullseye
	private static final Target PARIS = new Target(1L, "Paris", new GeoPoint(48.8566, 2.3522), 1);
	private static final Target MONTREAL = new Target(2L, "Montreal", new GeoPoint(45.5017, -73.5673), 2);
	private static final Target KINSHASA = new Target(3L, "Kinshasa", new GeoPoint(-4.4419, 15.2663), 3);
	private static final Target ABIDJAN = new Target(4L, "Abidjan", new GeoPoint(5.3600, -4.0083), 4);
	private static final Target CASABLANCA = new Target(5L, "Casablanca", new GeoPoint(33.5731, -7.5898), 5);

	private static final List<Target> TARGETS =
			List.of(PARIS, MONTREAL, KINSHASA, ABIDJAN, CASABLANCA);

	private PlaySession newSession() {
		return new PlaySession(TARGETS, BullseyeRadius.DEFAULT);
	}

	@Test
	void tapInsideTheBullseyeIsAHitRevealingThatTarget() {
		PlaySession session = newSession();

		// Versailles: ~14 km from the Paris target, well inside 50 km
		GuessResult result = session.submitGuess(new GeoPoint(48.8049, 2.1204));

		GuessResult.Hit hit = assertInstanceOf(GuessResult.Hit.class, result);
		assertEquals(PARIS, hit.target());
		assertEquals(Score.FOUND_TARGET, hit.points());
		assertEquals(7, hit.guessesRemaining());
	}

	@Test
	void tapInsideTheBullseyeIsOnlyHitIfTargetWasntAlreadyFound() {
		PlaySession session = newSession();
		
		session.submitGuess(PARIS.location());
		GuessResult result = session.submitGuess(PARIS.location());

		GuessResult.Miss miss = assertInstanceOf(GuessResult.Miss.class, result);
		assertEquals(6, miss.guessesRemaining());
		assertEquals(CASABLANCA.location().distanceTo(PARIS.location()), miss.toClosestUnfound());
	}

	@Test
	void tapOutsideTheBullseyeIsAMissRevealingTheDistanceToTheClosestUnfoundTarget() {
		PlaySession session = newSession();

		// Marseille is sufficiently far enough from any target
		GeoPoint marseille = new GeoPoint(43.2965, 5.3698);
		GuessResult result = session.submitGuess(marseille);

		GuessResult.Miss miss = assertInstanceOf(GuessResult.Miss.class, result);
		assertEquals(marseille.distanceTo(PARIS.location()), miss.toClosestUnfound());
		assertEquals(7, miss.guessesRemaining());
	}

	@Test
	void distanceToUnfoundTargetIgnoresFoundTargets() {
		PlaySession session = newSession();

		session.submitGuess(PARIS.location());

		GeoPoint marseille = new GeoPoint(43.2965, 5.3698);
		GuessResult result = session.submitGuess(marseille);
		GuessResult.Miss miss = assertInstanceOf(GuessResult.Miss.class, result);
	
		assertEquals(6, miss.guessesRemaining());
		assertEquals(marseille.distanceTo(CASABLANCA.location()), miss.toClosestUnfound());
	}

	@Test
	void firstTapIsAMissSecondTapIsAHitDoesntThrow() {
		PlaySession session = newSession();

		GeoPoint marseille = new GeoPoint(43.2965, 5.3698);
		session.submitGuess(marseille);

		GuessResult result = session.submitGuess(PARIS.location());
		assertInstanceOf(GuessResult.Hit.class, result);
	}
}
