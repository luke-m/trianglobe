package com.trianglobe.game;

import com.trianglobe.geography.Atlas;
import com.trianglobe.geography.GeoPoint;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.trianglobe.Concurrently;
import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestPuzzles;
import com.trianglobe.content.PublishedPuzzle;
import com.trianglobe.content.PublishedPuzzles;
import com.trianglobe.player.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 001 AC 2, 5, 6 and the plan's "rebuilt session behaves like the
 * original" — this time through real Postgres rows.
 */
class PlaySessionStoreTest extends PostgresIntegrationTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
	private static final GeoPoint FAR_FROM_EVERYTHING = new GeoPoint(-60.0, -150.0);

	private static final Atlas ATLAS = Atlas.fromClasspath();

	@Autowired
	private PlaySessionStore store;
	@Autowired
	private PublishedPuzzles publishedPuzzles;
	@Autowired
	private Players players;
	@Autowired
	private PlatformTransactionManager transactions;

	private long playerId;
	private PublishedPuzzle puzzle;

	@BeforeEach
	void aPlayerAndTodaysPuzzle() {
		TestPuzzles.insert(jdbc, DAY, "PUBLISHED");
		puzzle = publishedPuzzles.forDate(DAY).orElseThrow();
		playerId = players.idForDevice(UUID.randomUUID());
	}

	private long sessionRows() {
		return jdbc.sql("select count(*) from play_session").query(Long.class).single();
	}

	@Test
	void firstStartStoresOneFreshSession() {
		long id = store.startOrGet(playerId, puzzle.id()).id();

		assertEquals(1, sessionRows());
		var row = jdbc.sql("select player_id, puzzle_id, guesses_used, completed_at, score from play_session where id = ?")
				.param(id).query().singleRow();
		assertEquals(playerId, ((Number) row.get("player_id")).longValue());
		assertEquals(puzzle.id(), ((Number) row.get("puzzle_id")).longValue());
		assertEquals(0, ((Number) row.get("guesses_used")).intValue());
		assertNull(row.get("completed_at"));
		assertNull(row.get("score"));
	}

	@Test
	void onlyTheCallThatInsertedReportsTheSessionAsCreated() {
		assertTrue(store.startOrGet(playerId, puzzle.id()).created());
		assertFalse(store.startOrGet(playerId, puzzle.id()).created());
	}

	@Test
	void startingAgainReturnsTheSameSession() {
		long first = store.startOrGet(playerId, puzzle.id()).id();

		long second = store.startOrGet(playerId, puzzle.id()).id();

		assertEquals(first, second);
		assertEquals(1, sessionRows());
	}

	@RepeatedTest(5)
	void simultaneousStartsCreateExactlyOneSession() throws Exception {
		List<Long> ids = Concurrently.run(8, () -> store.startOrGet(playerId, puzzle.id()).id());

		assertEquals(1, Set.copyOf(ids).size(), "every caller must get the same session id");
		assertEquals(1, sessionRows());
	}

	// --- ownership and locking (spec 002 AC 10) ------------------------------

	@Test
	void ownSessionIsFoundWithItsPuzzle() {
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();

		assertEquals(Optional.of(puzzle.id()), inTransaction(() -> store.lockOwned(sessionId, playerId)));
		assertEquals(Optional.of(puzzle.id()), store.findOwned(sessionId, playerId));
	}

	@Test
	void someoneElsesSessionIsNotFound() {
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();
		long otherPlayer = players.idForDevice(UUID.randomUUID());

		assertEquals(Optional.empty(), inTransaction(() -> store.lockOwned(sessionId, otherPlayer)));
		assertEquals(Optional.empty(), store.findOwned(sessionId, otherPlayer));
	}

	@Test
	void aSessionThatDoesNotExistIsNotFound() {
		assertEquals(Optional.empty(), inTransaction(() -> store.lockOwned(4711, playerId)));
		assertEquals(Optional.empty(), store.findOwned(4711, playerId));
	}

	@Test
	void lockingOutsideATransactionIsRefused() {
		// a row lock without a transaction would be released immediately and
		// protect nothing — the store refuses instead of pretending
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();

		assertThrows(IllegalTransactionStateException.class, () -> store.lockOwned(sessionId, playerId));
	}

	// --- writing guesses and completion (spec 002 AC 5, 6) -------------------

	@Test
	void appendedGuessesComeBackInOrderAndCountAsUsed() {
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();
		PlaySession session = PlaySessionFactory.fresh(puzzle, ATLAS);
		play(session, FAR_FROM_EVERYTHING);
		play(session, location(2));

		session.guesses().forEach(guess -> store.append(sessionId, guess));

		assertEquals(session.guesses(), store.guessesOf(sessionId));
		assertEquals(2, jdbc.sql("select guesses_used from play_session where id = ?")
				.param(sessionId).query(Integer.class).single());
	}

	@Test
	void completingWritesTheTimeAndTheScoreTogether() {
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();
		Instant at = Instant.parse("2026-12-16T11:30:00Z");

		store.complete(sessionId, at, new Score(575));

		var row = jdbc.sql("select completed_at, score from play_session where id = ?")
				.param(sessionId).query().singleRow();
		assertEquals(at, ((java.sql.Timestamp) row.get("completed_at")).toInstant());
		assertEquals(575, ((Number) row.get("score")).intValue());
	}

	private <T> T inTransaction(java.util.function.Supplier<T> work) {
		return new TransactionTemplate(transactions).execute(status -> work.get());
	}

	// --- stored guesses come back as a session that behaves like the original

	@Test
	void freshSessionRoundTrips() {
		assertRoundTrip(session -> { });
	}

	@Test
	void halfPlayedSessionRoundTrips() {
		assertRoundTrip(session -> {
			play(session, location(1));
			play(session, FAR_FROM_EVERYTHING);
			play(session, location(3));
		});
	}

	@Test
	void sessionFinishedByTheBudgetRoundTrips() {
		assertRoundTrip(session -> {
			for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
				play(session, FAR_FROM_EVERYTHING);
			}
		});
	}

	@Test
	void sessionFinishedByFindingEverythingRoundTrips() {
		assertRoundTrip(session -> {
			for (int rank = 1; rank <= 5; rank++) {
				play(session, location(rank));
			}
		});
	}

	/** As GuessService plays a tap: with its real place from the border data. */
	private static void play(PlaySession session, GeoPoint point) {
		session.submitGuess(point, ATLAS.placeOf(point));
	}

	@Test
	void hintsAndTapCountriesRoundTrip() {
		// spec 006 AC 9: Marseille is a miss in France while Paris is unfound
		assertRoundTrip(session -> {
			play(session, new GeoPoint(43.2965, 5.3698));
			play(session, FAR_FROM_EVERYTHING);
		});
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();
		Guess marseille = store.guessesOf(sessionId).getFirst();
		assertEquals(new Hint(HintLevel.COUNTRY, "250"), marseille.hint());
		assertEquals("250", marseille.tapCountry().value());
	}

	private GeoPoint location(int rank) {
		PublishedPuzzle.Target target = puzzle.targets().get(rank - 1);
		return new GeoPoint(target.lat(), target.lng());
	}

	private void assertRoundTrip(Consumer<PlaySession> play) {
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();
		PlaySession original = PlaySessionFactory.fresh(puzzle, ATLAS);
		play.accept(original);
		guessesAppended(sessionId, original.guesses());

		PlaySession restored = PlaySessionFactory.restore(puzzle, store.guessesOf(sessionId), ATLAS);

		assertEquals(original.guesses(), restored.guesses());
		assertEquals(original.guessesRemaining(), restored.guessesRemaining());
		assertEquals(original.isCompleted(), restored.isCompleted());
		if (original.isCompleted()) {
			assertEquals(original.score(), restored.score());
		}
	}

	private void guessesAppended(long sessionId, List<Guess> guesses) {
		guesses.forEach(guess -> store.append(sessionId, guess));
	}
}
