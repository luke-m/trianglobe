package com.trianglobe.game;

import com.trianglobe.geography.Place;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Distance;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A session rebuilt from stored guesses must behave exactly like the session
 * that produced them — otherwise a reload could hand a player fresh guesses or
 * let them hit an already found target again (spec 001, plan: game logic).
 */
class PlaySessionRestoreTest {

	private static final Target PARIS = new Target(1L, "Paris", new GeoPoint(48.8566, 2.3522), 1, Place.NOWHERE);
	private static final Target MONTREAL = new Target(2L, "Montreal", new GeoPoint(45.5017, -73.5673), 2, Place.NOWHERE);
	private static final Target KINSHASA = new Target(3L, "Kinshasa", new GeoPoint(-4.4419, 15.2663), 3, Place.NOWHERE);
	private static final Target ABIDJAN = new Target(4L, "Abidjan", new GeoPoint(5.3600, -4.0083), 4, Place.NOWHERE);
	private static final Target CASABLANCA = new Target(5L, "Casablanca", new GeoPoint(33.5731, -7.5898), 5, Place.NOWHERE);

	private static final List<Target> TARGETS =
			List.of(PARIS, MONTREAL, KINSHASA, ABIDJAN, CASABLANCA);

	/** Far from every target: always a miss. */
	private static final GeoPoint MARSEILLE = new GeoPoint(43.2965, 5.3698);

	private static PlaySession live() {
		return new PlaySession(TARGETS, BullseyeRadius.DEFAULT);
	}

	private static PlaySession restoredFrom(PlaySession original) {
		return PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, original.guesses());
	}

	private static void assertSameState(PlaySession original, PlaySession restored) {
		assertEquals(original.guessesRemaining(), restored.guessesRemaining());
		assertEquals(original.isCompleted(), restored.isCompleted());
		assertEquals(original.guesses(), restored.guesses());
	}

	// --- guessesRemaining -------------------------------------------------

	@Test
	void freshSessionHasTheWholeBudgetRemaining() {
		assertEquals(PlaySession.GUESS_BUDGET, live().guessesRemaining());
	}

	@Test
	void eachGuessUsesOneFromTheBudget() {
		PlaySession session = live();
		session.submitGuess(PARIS.location(), Place.NOWHERE);
		session.submitGuess(MARSEILLE, Place.NOWHERE);
		session.submitGuess(MARSEILLE, Place.NOWHERE);

		assertEquals(5, session.guessesRemaining());
	}

	@Test
	void finishedSessionKeepsItsLeftoverGuesses() {
		// spec 002 Q1 (amends 001 AC 11): five straight hits leave 3 of the
		// budget; they are reported, and count towards the score
		PlaySession session = live();
		TARGETS.forEach(target -> session.submitGuess(target.location(), Place.NOWHERE));

		assertTrue(session.isCompleted());
		assertEquals(3, session.guessesRemaining());
	}

	// --- restore: the four lifecycle cases ----------------------------------

	@Test
	void restoringAFreshSessionGivesAFreshSession() {
		PlaySession original = live();

		PlaySession restored = restoredFrom(original);

		assertSameState(original, restored);
		assertFalse(restored.isCompleted());
	}

	@Test
	void restoredHalfPlayedSessionContinuesExactlyLikeTheOriginal() {
		PlaySession original = live();
		original.submitGuess(PARIS.location(), Place.NOWHERE);
		original.submitGuess(MARSEILLE, Place.NOWHERE);
		original.submitGuess(MONTREAL.location(), Place.NOWHERE);

		PlaySession restored = restoredFrom(original);
		assertSameState(original, restored);

		// the found targets stay found: re-tapping Paris is a miss in both,
		// with the same distance feedback (closest UNFOUND target)
		assertEquals(original.submitGuess(PARIS.location(), Place.NOWHERE), restored.submitGuess(PARIS.location(), Place.NOWHERE));
		assertEquals(original.submitGuess(KINSHASA.location(), Place.NOWHERE), restored.submitGuess(KINSHASA.location(), Place.NOWHERE));
		assertSameState(original, restored);
	}

	@Test
	void restoredSessionFinishedByTheBudgetStaysFinished() {
		PlaySession original = live();
		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			original.submitGuess(MARSEILLE, Place.NOWHERE);
		}

		PlaySession restored = restoredFrom(original);

		assertSameState(original, restored);
		assertTrue(restored.isCompleted());
		assertEquals(original.score(), restored.score());
		assertThrows(SessionFinishedException.class, () -> restored.submitGuess(PARIS.location(), Place.NOWHERE));
	}

	@Test
	void restoredSessionFinishedByFindingEverythingStaysFinished() {
		PlaySession original = live();
		TARGETS.forEach(target -> original.submitGuess(target.location(), Place.NOWHERE));

		PlaySession restored = restoredFrom(original);

		assertSameState(original, restored);
		assertTrue(restored.isCompleted());
		assertEquals(original.score(), restored.score());
		assertThrows(SessionFinishedException.class, () -> restored.submitGuess(MARSEILLE, Place.NOWHERE));
	}

	@Test
	void restoredGuessListCannotBeModifiedFromOutside() {
		PlaySession restored = restoredFrom(live());

		assertThrows(UnsupportedOperationException.class,
				() -> restored.guesses().add(new Guess(1, MARSEILLE, null, new Distance(1), Hint.COLD, null)));
	}

	// --- restore: stored history that no real game could have produced ------

	@Test
	void rejectsAHitOnATargetThatIsNotInThePuzzle() {
		List<Guess> stored = List.of(new Guess(1, MARSEILLE, 99L, null, null, null));

		assertThrows(IllegalArgumentException.class,
				() -> PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, stored));
	}

	@Test
	void rejectsTheSameTargetFoundTwice() {
		List<Guess> stored = List.of(
				new Guess(1, PARIS.location(), PARIS.id(), null, null, null),
				new Guess(2, PARIS.location(), PARIS.id(), null, null, null));

		assertThrows(IllegalArgumentException.class,
				() -> PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, stored));
	}

	@Test
	void rejectsGuessesOutOfSequence() {
		List<Guess> stored = List.of(
				new Guess(1, MARSEILLE, null, new Distance(700), Hint.COLD, null),
				new Guess(3, MARSEILLE, null, new Distance(700), Hint.COLD, null));

		assertThrows(IllegalArgumentException.class,
				() -> PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, stored));
	}

	@Test
	void rejectsMoreGuessesThanTheBudget() {
		List<Guess> stored = new ArrayList<>();
		for (int seq = 1; seq <= PlaySession.GUESS_BUDGET + 1; seq++) {
			stored.add(new Guess(seq, MARSEILLE, null, new Distance(700), Hint.COLD, null));
		}

		assertThrows(IllegalArgumentException.class,
				() -> PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, stored));
	}

	@Test
	void rejectsAGuessAfterEveryTargetWasFound() {
		List<Guess> stored = new ArrayList<>();
		for (Target target : TARGETS) {
			stored.add(new Guess(stored.size() + 1, target.location(), target.id(), null, null, null));
		}
		stored.add(new Guess(stored.size() + 1, MARSEILLE, null, new Distance(700), Hint.COLD, null));

		assertThrows(IllegalArgumentException.class,
				() -> PlaySession.restore(TARGETS, BullseyeRadius.DEFAULT, stored));
	}
}
