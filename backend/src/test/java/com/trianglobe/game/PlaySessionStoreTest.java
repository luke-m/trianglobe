package com.trianglobe.game;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.trianglobe.Concurrently;
import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestPuzzles;
import com.trianglobe.content.PublishedPuzzle;
import com.trianglobe.content.PublishedPuzzles;
import com.trianglobe.player.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 001 AC 2, 5, 6 and the plan's "rebuilt session behaves like the
 * original" — this time through real Postgres rows.
 */
class PlaySessionStoreTest extends PostgresIntegrationTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
	private static final GeoPoint FAR_FROM_EVERYTHING = new GeoPoint(-60.0, -150.0);

	@Autowired
	private PlaySessionStore store;
	@Autowired
	private PublishedPuzzles publishedPuzzles;
	@Autowired
	private Players players;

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

	// --- stored guesses come back as a session that behaves like the original

	@Test
	void freshSessionRoundTrips() {
		assertRoundTrip(session -> { });
	}

	@Test
	void halfPlayedSessionRoundTrips() {
		assertRoundTrip(session -> {
			session.submitGuess(location(1));
			session.submitGuess(FAR_FROM_EVERYTHING);
			session.submitGuess(location(3));
		});
	}

	@Test
	void sessionFinishedByTheBudgetRoundTrips() {
		assertRoundTrip(session -> {
			for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
				session.submitGuess(FAR_FROM_EVERYTHING);
			}
		});
	}

	@Test
	void sessionFinishedByFindingEverythingRoundTrips() {
		assertRoundTrip(session -> {
			for (int rank = 1; rank <= 5; rank++) {
				session.submitGuess(location(rank));
			}
		});
	}

	private GeoPoint location(int rank) {
		PublishedPuzzle.Target target = puzzle.targets().get(rank - 1);
		return new GeoPoint(target.lat(), target.lng());
	}

	private void assertRoundTrip(Consumer<PlaySession> play) {
		long sessionId = store.startOrGet(playerId, puzzle.id()).id();
		PlaySession original = PlaySessionFactory.fresh(puzzle);
		play.accept(original);
		writeGuesses(sessionId, original.guesses());

		PlaySession restored = PlaySessionFactory.restore(puzzle, store.guessesOf(sessionId));

		assertEquals(original.guesses(), restored.guesses());
		assertEquals(original.guessesRemaining(), restored.guessesRemaining());
		assertEquals(original.isCompleted(), restored.isCompleted());
		if (original.isCompleted()) {
			assertEquals(original.score(), restored.score());
		}
	}

	/** Test-side writer: feature 002 brings the production one. */
	private void writeGuesses(long sessionId, List<Guess> guesses) {
		for (Guess guess : guesses) {
			jdbc.sql("""
					insert into guess (session_id, seq, lat, lng, matched_target_id, distance_km)
					values (?, ?, ?, ?, ?, ?)""")
					.params(sessionId, guess.seq(), guess.point().lat(), guess.point().lng(),
							guess.matchedTargetId(),
							guess.distanceToClosestUnfound() == null ? null : guess.distanceToClosestUnfound().km())
					.update();
		}
	}
}
