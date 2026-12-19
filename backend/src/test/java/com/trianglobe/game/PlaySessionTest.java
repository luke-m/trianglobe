package com.trianglobe.game;

import com.trianglobe.geography.Place;

import com.trianglobe.geography.GeoPoint;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaySessionTest {

	// a real puzzle shape: 5 ranked targets, default 50 km bullseye
	private static final Target PARIS = new Target(1L, "Paris", new GeoPoint(48.8566, 2.3522), 1, Place.NOWHERE);
	private static final Target MONTREAL = new Target(2L, "Montreal", new GeoPoint(45.5017, -73.5673), 2, Place.NOWHERE);
	private static final Target KINSHASA = new Target(3L, "Kinshasa", new GeoPoint(-4.4419, 15.2663), 3, Place.NOWHERE);
	private static final Target ABIDJAN = new Target(4L, "Abidjan", new GeoPoint(5.3600, -4.0083), 4, Place.NOWHERE);
	private static final Target CASABLANCA = new Target(5L, "Casablanca", new GeoPoint(33.5731, -7.5898), 5, Place.NOWHERE);

	private static final List<Target> TARGETS =
			List.of(PARIS, MONTREAL, KINSHASA, ABIDJAN, CASABLANCA);

	/** Far enough from every target to always be a miss. */
	private static final GeoPoint MARSEILLE = new GeoPoint(43.2965, 5.3698);

	private PlaySession newSession() {
		return new PlaySession(TARGETS, BullseyeRadius.DEFAULT);
	}

	private void findAllTargets(PlaySession session) {
		for (Target target : TARGETS) {
			session.submitGuess(target.location(), Place.NOWHERE);
		}
	}

	@Test
	void aSessionNeedsAtLeastOneTarget() {
		// without this the session would report itself completed on creation:
		// "every target found" is vacuously true for an empty list
		assertThrows(IllegalArgumentException.class,
				() -> new PlaySession(List.of(), BullseyeRadius.DEFAULT));
	}

	@Test
	void tapInsideTheBullseyeIsAHitRevealingThatTarget() {
		PlaySession session = newSession();

		// Versailles: ~14 km from the Paris target, well inside 50 km
		GuessResult result = session.submitGuess(new GeoPoint(48.8049, 2.1204), Place.NOWHERE);

		GuessResult.Hit hit = assertInstanceOf(GuessResult.Hit.class, result);
		assertEquals(PARIS, hit.target());
		assertEquals(Score.FOUND_TARGET, hit.points());
		assertEquals(7, hit.guessesRemaining());
	}

	@Test
	void tapInsideTheBullseyeIsOnlyHitIfTargetWasntAlreadyFound() {
		PlaySession session = newSession();
		
		session.submitGuess(PARIS.location(), Place.NOWHERE);
		GuessResult result = session.submitGuess(PARIS.location(), Place.NOWHERE);

		GuessResult.Miss miss = assertInstanceOf(GuessResult.Miss.class, result);
		assertEquals(6, miss.guessesRemaining());
		assertEquals(CASABLANCA.location().distanceTo(PARIS.location()), session.guesses().getLast().distanceToClosestUnfound());
	}

	@Test
	void tapOutsideTheBullseyeIsAMissStoringTheDistanceToTheClosestUnfoundTarget() {
		PlaySession session = newSession();

		// Marseille is sufficiently far enough from any target
		GuessResult result = session.submitGuess(MARSEILLE, Place.NOWHERE);

		GuessResult.Miss miss = assertInstanceOf(GuessResult.Miss.class, result);
		assertEquals(MARSEILLE.distanceTo(PARIS.location()), session.guesses().getLast().distanceToClosestUnfound());
		assertEquals(7, miss.guessesRemaining());
	}

	@Test
	void distanceToUnfoundTargetIgnoresFoundTargets() {
		PlaySession session = newSession();

		session.submitGuess(PARIS.location(), Place.NOWHERE);

		GuessResult result = session.submitGuess(MARSEILLE, Place.NOWHERE);
		GuessResult.Miss miss = assertInstanceOf(GuessResult.Miss.class, result);
	
		assertEquals(6, miss.guessesRemaining());
		assertEquals(MARSEILLE.distanceTo(CASABLANCA.location()), session.guesses().getLast().distanceToClosestUnfound());
	}

	@Test
	void firstTapIsAMissSecondTapIsAHitDoesntThrow() {
		PlaySession session = newSession();

		session.submitGuess(MARSEILLE, Place.NOWHERE);

		GuessResult result = session.submitGuess(PARIS.location(), Place.NOWHERE);
		assertInstanceOf(GuessResult.Hit.class, result);
	}

	// --- overlapping bullseyes (SPEC §2: the closest target is found) ---

	// two targets ~40 km apart on one parallel, so 50 km bullseyes overlap
	private static final Target WEST = new Target(11L, "West", new GeoPoint(48.8566, 2.3522), 1, Place.NOWHERE);
	private static final Target EAST = new Target(12L, "East", new GeoPoint(48.8566, 2.9000), 2, Place.NOWHERE);

	@Test
	void tapInsideTwoBullseyesFindsTheCloserTargetEvenWithTheHigherRank() {
		PlaySession session = new PlaySession(List.of(WEST, EAST), BullseyeRadius.DEFAULT);

		// ~15 km from East (rank 2), ~25 km from West (rank 1)
		GuessResult result = session.submitGuess(new GeoPoint(48.8566, 2.7000), Place.NOWHERE);

		assertEquals(EAST, assertInstanceOf(GuessResult.Hit.class, result).target());
		assertFalse(session.isCompleted()); // West is still unfound
	}

	@Test
	void tapInsideTwoBullseyesFindsTheCloserTargetWhateverTheTargetOrder() {
		PlaySession session = new PlaySession(List.of(EAST, WEST), BullseyeRadius.DEFAULT);

		// ~7 km from West, ~33 km from East; West listed second
		GuessResult result = session.submitGuess(new GeoPoint(48.8566, 2.4500), Place.NOWHERE);

		assertEquals(WEST, assertInstanceOf(GuessResult.Hit.class, result).target());
	}

	// --- completion (SPEC §2: the session ends on all-found or budget spent) ---

	@Test
	void aFreshSessionIsNotCompleted() {
		assertFalse(newSession().isCompleted());
	}

	@Test
	void sessionIsStillRunningWhileTargetsRemainAndGuessesAreLeft() {
		PlaySession session = newSession();

		session.submitGuess(PARIS.location(), Place.NOWHERE);
		session.submitGuess(MARSEILLE, Place.NOWHERE);

		assertFalse(session.isCompleted());
	}

	@Test
	void findingEveryTargetCompletesTheSession() {
		PlaySession session = newSession();

		findAllTargets(session);

		// 5 guesses used, 3 still in the budget — all-found ends it anyway
		assertTrue(session.isCompleted());
	}

	@Test
	void spendingTheWholeGuessBudgetCompletesTheSession() {
		PlaySession session = newSession();

		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			session.submitGuess(MARSEILLE, Place.NOWHERE);
		}

		assertTrue(session.isCompleted());
	}

	@Test
	void theHitThatFindsTheLastTargetReportsTheLeftoverGuesses() {
		// spec 002 Q1: leftover budget is kept and reported, also on the
		// finishing hit — "finished" is a separate fact, not "0 remaining"
		PlaySession session = newSession();
		for (int i = 0; i < 4; i++) {
			session.submitGuess(TARGETS.get(i).location(), Place.NOWHERE);
		}

		GuessResult.Hit last = assertInstanceOf(GuessResult.Hit.class, session.submitGuess(CASABLANCA.location(), Place.NOWHERE));

		assertTrue(session.isCompleted());
		assertEquals(3, last.guessesRemaining());
		assertEquals(3, session.guessesRemaining());
	}

	@Test
	void spendingTheBudgetLeavesNothingRemaining() {
		PlaySession session = newSession();
		GuessResult result = null;
		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			result = session.submitGuess(MARSEILLE, Place.NOWHERE);
		}

		assertEquals(0, assertInstanceOf(GuessResult.Miss.class, result).guessesRemaining());
		assertEquals(0, session.guessesRemaining());
	}

	@Test
	void completedSessionRejectsFurtherGuesses() {
		PlaySession session = newSession();
		findAllTargets(session);

		// the aggregate refuses — no service outside it gets to decide this
		assertThrows(SessionFinishedException.class, () -> session.submitGuess(MARSEILLE, Place.NOWHERE));
	}

	@Test
	void exhaustedSessionRejectsFurtherGuesses() {
		PlaySession session = newSession();
		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			session.submitGuess(MARSEILLE, Place.NOWHERE);
		}

		assertThrows(SessionFinishedException.class, () -> session.submitGuess(PARIS.location(), Place.NOWHERE));
	}

	// --- scoring (SPEC §2: 100 per target, 25 per unused guess, max 575) ---

	@Test
	void scoreIsNotAvailableWhileTheSessionIsRunning() {
		PlaySession session = newSession();
		session.submitGuess(PARIS.location(), Place.NOWHERE);

		// mirrors play_session's session_score_iff_completed constraint:
		// a score exists exactly when the session is finished, never before
		assertThrows(SessionNotFinishedException.class, session::score);
	}

	@Test
	void findingEverythingWithGuessesToSpareScoresTheMaximum() {
		PlaySession session = newSession();

		findAllTargets(session);

		// 5 × 100 + 3 unused × 25 = 575, the ceiling ScoreTest documents
		assertEquals(new Score(575), session.score());
	}

	@Test
	void scoreCountsFoundTargetsAndUnusedGuessesTogether() {
		PlaySession session = newSession();

		session.submitGuess(MARSEILLE, Place.NOWHERE);
		session.submitGuess(MARSEILLE, Place.NOWHERE);
		findAllTargets(session);

		// 7 guesses used: 5 × 100 + 1 unused × 25
		assertEquals(new Score(525), session.score());
	}

	@Test
	void spendingEveryGuessWithoutFindingAnythingScoresZero() {
		PlaySession session = newSession();

		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			session.submitGuess(MARSEILLE, Place.NOWHERE);
		}

		// no targets, no unused guesses
		assertEquals(Score.ZERO, session.score());
	}
}
