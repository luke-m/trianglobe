package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import com.trianglobe.Concurrently;
import com.trianglobe.MutableClock;
import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestClockConfig;
import com.trianglobe.TestPuzzles;
import com.trianglobe.player.Players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Spec 002 AC 5, 6, 8, 9, 10, 11: the guess use case against real Postgres. */
@Import(TestClockConfig.class)
class GuessServiceTest extends PostgresIntegrationTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
	private static final Instant NOW = Instant.parse("2026-12-16T11:00:00Z");
	private static final GeoPoint FAR_FROM_EVERYTHING = new GeoPoint(-60.0, -150.0);

	@Autowired
	private GuessService service;
	@Autowired
	private Players players;
	@Autowired
	private PlaySessionStore store;
	@Autowired
	private MutableClock clock;

	private UUID device;
	private long sessionId;

	@BeforeEach
	void aStartedSession() {
		clock.set(NOW);
		long puzzleId = TestPuzzles.insert(jdbc, DAY, "PUBLISHED");
		device = UUID.randomUUID();
		sessionId = store.startOrGet(players.idForDevice(device), puzzleId).id();
	}

	private static GeoPoint target(int rank) {
		TestPuzzles.FixtureTarget target = TestPuzzles.TARGETS.get(rank - 1);
		return new GeoPoint(target.lat(), target.lng());
	}

	private long guessRows() {
		return jdbc.sql("select count(*) from guess").query(Long.class).single();
	}

	private Object sessionColumn(String column) {
		return jdbc.sql("select " + column + " from play_session where id = ?").param(sessionId).query().singleRow().get(column);
	}

	// AC 5
	@Test
	void aHitAndAMissAreStoredInOrder() {
		service.guess(device, sessionId, target(2));
		service.guess(device, sessionId, FAR_FROM_EVERYTHING);

		var rows = jdbc.sql("select seq, matched_target_id, distance_km from guess where session_id = ? order by seq")
				.param(sessionId).query().listOfRows();
		assertEquals(2, rows.size());
		assertEquals(1, ((Number) rows.get(0).get("seq")).intValue());
		assertEquals(jdbc.sql("select id from target where rank = 2").query(Long.class).single(),
				((Number) rows.get(0).get("matched_target_id")).longValue());
		assertNull(rows.get(0).get("distance_km"));
		assertNull(rows.get(1).get("matched_target_id"));
		assertEquals(2, ((Number) sessionColumn("guesses_used")).intValue());
		assertNull(sessionColumn("completed_at"));
		assertNull(sessionColumn("score"));
	}

	// AC 6
	@Test
	void theFinishingGuessAlsoStoresCompletionAndScore() {
		for (int rank = 1; rank <= 4; rank++) {
			assertFalse(service.guess(device, sessionId, target(rank)).completed());
		}

		GuessService.Guessed last = service.guess(device, sessionId, target(5));

		assertTrue(last.completed());
		assertEquals(3, assertInstanceOf(GuessResult.Hit.class, last.result()).guessesRemaining());
		assertEquals(NOW, ((java.sql.Timestamp) sessionColumn("completed_at")).toInstant());
		assertEquals(575, ((Number) sessionColumn("score")).intValue());
	}

	@Test
	void spendingTheBudgetStoresCompletionWithTheScoreEarned() {
		service.guess(device, sessionId, target(1));
		for (int i = 0; i < 7; i++) {
			service.guess(device, sessionId, FAR_FROM_EVERYTHING);
		}

		assertEquals(100, ((Number) sessionColumn("score")).intValue());
		assertEquals(8, ((Number) sessionColumn("guesses_used")).intValue());
	}

	// AC 8
	@Test
	void aGuessOnAFinishedSessionIsRejectedAndStoresNothing() {
		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			service.guess(device, sessionId, FAR_FROM_EVERYTHING);
		}

		assertThrows(SessionFinishedException.class, () -> service.guess(device, sessionId, target(1)));

		assertEquals(8, guessRows());
	}

	// AC 10
	@Test
	void someoneElsesSessionIsNotFoundAndNothingIsStored() {
		UUID otherDevice = UUID.randomUUID();
		players.idForDevice(otherDevice);

		assertThrows(SessionNotFoundException.class, () -> service.guess(otherDevice, sessionId, target(1)));

		assertEquals(0, guessRows());
	}

	@Test
	void anUnknownSessionIsNotFound() {
		assertThrows(SessionNotFoundException.class, () -> service.guess(device, sessionId + 1000, target(1)));
	}

	// AC 11
	@Test
	void anUnknownDeviceIsNotFoundAndCreatesNoPlayer() {
		assertThrows(SessionNotFoundException.class, () -> service.guess(UUID.randomUUID(), sessionId, target(1)));

		assertEquals(1, jdbc.sql("select count(*) from player").query(Long.class).single());
	}

	// --- AC 9: concurrency ---------------------------------------------------

	/** What one concurrent caller experienced: a result, or the exception it got. */
	private Object attempt(GeoPoint point) {
		try {
			return service.guess(device, sessionId, point);
		}
		catch (RuntimeException e) {
			return e;
		}
	}

	@RepeatedTest(5)
	void eightSimultaneousGuessesAreAllCountedOneAfterTheOther() throws Exception {
		List<Object> outcomes = Concurrently.run(PlaySession.GUESS_BUDGET, () -> attempt(FAR_FROM_EVERYTHING));

		assertTrue(outcomes.stream().allMatch(GuessService.Guessed.class::isInstance),
				"every guess must be accepted, got " + outcomes);
		List<Integer> seqs = jdbc.sql("select seq from guess where session_id = ? order by seq")
				.param(sessionId).query(Integer.class).list();
		assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8), seqs);
		assertEquals(8, ((Number) sessionColumn("guesses_used")).intValue());
		assertEquals(0, ((Number) sessionColumn("score")).intValue());
	}

	@RepeatedTest(5)
	void withOneGuessLeftOnlyOneOfTwoSimultaneousGuessesIsAccepted() throws Exception {
		for (int i = 0; i < PlaySession.GUESS_BUDGET - 1; i++) {
			service.guess(device, sessionId, FAR_FROM_EVERYTHING);
		}

		List<Object> outcomes = Concurrently.run(2, () -> attempt(FAR_FROM_EVERYTHING));

		assertEquals(1, outcomes.stream().filter(GuessService.Guessed.class::isInstance).count(),
				"exactly one accepted, got " + outcomes);
		assertEquals(1, outcomes.stream().filter(SessionFinishedException.class::isInstance).count(),
				"the other rejected as finished, got " + outcomes);
		assertEquals(8, guessRows());
	}
}
