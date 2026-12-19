package com.trianglobe.content;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestPuzzles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Spec 001 AC 8 and 10: only a PUBLISHED puzzle for exactly that date counts. */
class PublishedPuzzlesTest extends PostgresIntegrationTest {

	private static final LocalDate DAY = LocalDate.of(2026, 12, 16);

	@Autowired
	private PublishedPuzzles publishedPuzzles;

	@Test
	void findsThePublishedPuzzleForTheDateWithItsTargetsInRankOrder() {
		long id = TestPuzzles.insert(jdbc, DAY, "PUBLISHED");

		PublishedPuzzle puzzle = publishedPuzzles.forDate(DAY).orElseThrow();

		assertEquals(id, puzzle.id());
		assertEquals(TestPuzzles.QUESTION, puzzle.questionText());
		assertEquals(TestPuzzles.BULLSEYE_RADIUS_KM, puzzle.bullseyeRadiusKm());
		List<Integer> ranks = puzzle.targets().stream().map(PublishedPuzzle.Target::rank).toList();
		assertEquals(List.of(1, 2, 3, 4, 5), ranks);
		assertEquals("Paris", puzzle.targets().getFirst().name());
		assertEquals(48.8566, puzzle.targets().getFirst().lat());
		assertEquals(2.3522, puzzle.targets().getFirst().lng());
		assertEquals("250", puzzle.targets().getFirst().countryCode());
	}

	@Test
	void ignoresDraftPuzzles() {
		TestPuzzles.insert(jdbc, DAY, "DRAFT");

		assertEquals(Optional.empty(), publishedPuzzles.forDate(DAY));
	}

	@Test
	void ignoresScheduledPuzzles() {
		TestPuzzles.insert(jdbc, DAY, "SCHEDULED");

		assertEquals(Optional.empty(), publishedPuzzles.forDate(DAY));
	}

	@Test
	void ignoresPuzzlesOfOtherDays() {
		TestPuzzles.insert(jdbc, DAY.minusDays(1), "PUBLISHED");
		TestPuzzles.insert(jdbc, DAY.plusDays(1), "PUBLISHED");

		assertTrue(publishedPuzzles.forDate(DAY).isEmpty());
	}

	// --- by id: the puzzle a session belongs to (spec 002) ----------------

	@Test
	void findsAPuzzleByIdWithItsTargetsInRankOrder() {
		TestPuzzles.insert(jdbc, DAY.minusDays(1), "PUBLISHED");
		long id = TestPuzzles.insert(jdbc, DAY, "PUBLISHED");

		PublishedPuzzle puzzle = publishedPuzzles.byId(id).orElseThrow();

		assertEquals(id, puzzle.id());
		assertEquals(List.of(1, 2, 3, 4, 5), puzzle.targets().stream().map(PublishedPuzzle.Target::rank).toList());
		assertEquals("Paris", puzzle.targets().getFirst().name());
	}

	@Test
	void anUnknownIdFindsNothing() {
		assertTrue(publishedPuzzles.byId(4711).isEmpty());
	}
}
