package com.trianglobe.game;

import com.trianglobe.geography.Place;

import com.trianglobe.geography.GeoPoint;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 002 AC 13, 14, 16: what a session gives out about itself — the history
 * while playing (found targets only), everything once it is finished.
 */
class PlaySessionRevealTest {

	private static final Target PARIS = new Target(1L, "Paris", new GeoPoint(48.8566, 2.3522), 1, Place.NOWHERE);
	private static final Target MONTREAL = new Target(2L, "Montreal", new GeoPoint(45.5017, -73.5673), 2, Place.NOWHERE);
	private static final Target KINSHASA = new Target(3L, "Kinshasa", new GeoPoint(-4.4419, 15.2663), 3, Place.NOWHERE);
	private static final Target ABIDJAN = new Target(4L, "Abidjan", new GeoPoint(5.3600, -4.0083), 4, Place.NOWHERE);
	private static final Target CASABLANCA = new Target(5L, "Casablanca", new GeoPoint(33.5731, -7.5898), 5, Place.NOWHERE);

	private static final List<Target> TARGETS =
			List.of(PARIS, MONTREAL, KINSHASA, ABIDJAN, CASABLANCA);

	/** Far from every target: always a miss. */
	private static final GeoPoint MARSEILLE = new GeoPoint(43.2965, 5.3698);

	private static PlaySession newSession() {
		return new PlaySession(TARGETS, BullseyeRadius.DEFAULT);
	}

	// --- score breakdown -------------------------------------------------

	@Test
	void allFoundWithThreeLeftIsTheMaximum() {
		PlaySession session = newSession();
		TARGETS.forEach(target -> session.submitGuess(target.location(), Place.NOWHERE));

		ScoreBreakdown breakdown = session.scoreBreakdown();

		assertEquals(5, breakdown.targetsFound());
		assertEquals(3, breakdown.unusedGuesses());
		assertEquals(new Score(500), breakdown.forTargets());
		assertEquals(new Score(75), breakdown.forUnusedGuesses());
		assertEquals(new Score(575), breakdown.total());
		assertEquals(session.score(), breakdown.total());
	}

	@Test
	void budgetSpentWithTwoFoundEarnsNoBonus() {
		PlaySession session = newSession();
		session.submitGuess(PARIS.location(), Place.NOWHERE);
		session.submitGuess(MONTREAL.location(), Place.NOWHERE);
		for (int i = 0; i < 6; i++) {
			session.submitGuess(MARSEILLE, Place.NOWHERE);
		}

		ScoreBreakdown breakdown = session.scoreBreakdown();

		assertEquals(new Score(200), breakdown.forTargets());
		assertEquals(Score.ZERO, breakdown.forUnusedGuesses());
		assertEquals(new Score(200), breakdown.total());
	}

	@Test
	void allFoundOnTheEighthGuessEarnsNoBonus() {
		PlaySession session = newSession();
		for (int i = 0; i < 3; i++) {
			session.submitGuess(MARSEILLE, Place.NOWHERE);
		}
		TARGETS.forEach(target -> session.submitGuess(target.location(), Place.NOWHERE));

		assertEquals(new Score(500), session.scoreBreakdown().total());
	}

	@Test
	void breakdownIsNotAvailableWhileRunning() {
		PlaySession session = newSession();
		session.submitGuess(PARIS.location(), Place.NOWHERE);

		assertThrows(SessionNotFinishedException.class, session::scoreBreakdown);
	}

	// --- reveal ------------------------------------------------------------

	@Test
	void revealIsRefusedWhileTheSessionIsRunning() {
		PlaySession session = newSession();
		session.submitGuess(PARIS.location(), Place.NOWHERE);

		assertThrows(SessionNotFinishedException.class, session::reveal);
	}

	@Test
	void revealIsRefusedForAFreshSession() {
		assertThrows(SessionNotFinishedException.class, newSession()::reveal);
	}

	@Test
	void revealShowsEveryTargetWhichGuessFoundItEveryGuessAndTheScore() {
		PlaySession session = newSession();
		session.submitGuess(MONTREAL.location(), Place.NOWHERE);   // 1: hit Montreal
		session.submitGuess(MARSEILLE, Place.NOWHERE);             // 2: miss
		session.submitGuess(PARIS.location(), Place.NOWHERE);      // 3: hit Paris
		for (int i = 0; i < 5; i++) {
			session.submitGuess(MARSEILLE, Place.NOWHERE);          // 4–8: misses
		}

		Reveal reveal = session.reveal();

		assertEquals(TARGETS, reveal.targets().stream().map(Reveal.RevealedTarget::target).toList());
		assertEquals(3, reveal.targets().get(0).foundByGuess());   // Paris
		assertEquals(1, reveal.targets().get(1).foundByGuess());   // Montreal
		assertNull(reveal.targets().get(2).foundByGuess());
		assertFalse(reveal.targets().get(2).isFound());
		assertTrue(reveal.targets().get(0).isFound());

		assertEquals(8, reveal.guesses().size());
		assertEquals(session.history(), reveal.guesses());
		assertEquals(new Score(200), reveal.score().total());
	}

	// --- history -----------------------------------------------------------

	@Test
	void freshSessionHasNoHistory() {
		assertEquals(List.of(), newSession().history());
	}

	@Test
	void historyListsEachGuessWithItsOutcomeInOrder() {
		PlaySession session = newSession();
		session.submitGuess(MARSEILLE, Place.NOWHERE);
		session.submitGuess(KINSHASA.location(), Place.NOWHERE);

		List<PlayedGuess> history = session.history();

		assertEquals(2, history.size());
		PlayedGuess.Miss miss = assertInstanceOf(PlayedGuess.Miss.class, history.get(0));
		assertEquals(1, miss.seq());
		assertEquals(MARSEILLE, miss.point());
		assertEquals(Hint.COLD, miss.hint());
		assertEquals(MARSEILLE.distanceTo(PARIS.location()), session.guesses().get(0).distanceToClosestUnfound());

		PlayedGuess.Hit hit = assertInstanceOf(PlayedGuess.Hit.class, history.get(1));
		assertEquals(2, hit.seq());
		assertEquals(KINSHASA.location(), hit.point());
		assertEquals(KINSHASA, hit.target());
	}

	@Test
	void historyOfARestoredSessionMatchesTheOriginal() {
		PlaySession original = newSession();
		original.submitGuess(ABIDJAN.location(), Place.NOWHERE);
		original.submitGuess(MARSEILLE, Place.NOWHERE);

		PlaySession restored = PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, original.guesses());

		assertEquals(original.history(), restored.history());
	}

	// --- guess results carry their seq (spec 002 AC 1/2) --------------------

	@Test
	void guessResultsCarryTheNumberOfTheStoredGuess() {
		PlaySession session = newSession();

		assertEquals(1, session.submitGuess(MARSEILLE, Place.NOWHERE).seq());
		assertEquals(2, session.submitGuess(PARIS.location(), Place.NOWHERE).seq());
	}
}
