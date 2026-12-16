package com.trianglobe.game;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestPuzzles;
import com.trianglobe.content.PuzzleDay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Spec 001 AC 8: check first, write afterwards — a failed start leaves no trace. */
class StartSessionServiceTest extends PostgresIntegrationTest {

	@Autowired
	private StartSessionService service;
	@Autowired
	private PuzzleDay puzzleDay;

	private long rows(String table) {
		return jdbc.sql("select count(*) from " + table).query(Long.class).single();
	}

	@Test
	void noPuzzleTodayWritesNothingNotEvenThePlayer() {
		TestPuzzles.insert(jdbc, puzzleDay.today().minusDays(1), "PUBLISHED");

		assertThrows(NoPuzzleTodayException.class, () -> service.start(UUID.randomUUID()));

		assertEquals(0, rows("player"));
		assertEquals(0, rows("play_session"));
	}

	@Test
	void firstStartCreatesTheSessionAndSaysSo() {
		TestPuzzles.insert(jdbc, puzzleDay.today(), "PUBLISHED");

		StartSessionService.Started started = service.start(UUID.randomUUID());

		assertTrue(started.created());
		assertEquals(PlaySession.GUESS_BUDGET, started.session().guessesRemaining());
		assertEquals(TestPuzzles.QUESTION, started.puzzle().questionText());
		assertEquals(1, rows("player"));
		assertEquals(1, rows("play_session"));
	}

	@Test
	void secondStartReturnsTheExistingSession() {
		TestPuzzles.insert(jdbc, puzzleDay.today(), "PUBLISHED");
		UUID device = UUID.randomUUID();
		StartSessionService.Started first = service.start(device);

		StartSessionService.Started second = service.start(device);

		assertFalse(second.created());
		assertEquals(first.sessionId(), second.sessionId());
		assertEquals(1, rows("play_session"));
	}
}
