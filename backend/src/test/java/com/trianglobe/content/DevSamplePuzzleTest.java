package com.trianglobe.content;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestPuzzles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 001 AC 12: a sample puzzle exists for local play, and the mechanism
 * that creates it does not exist at all outside the dev profile — production
 * runs without a profile.
 */
class DevSamplePuzzleTest {

	@Nested
	class WithoutTheDevProfile extends PostgresIntegrationTest {

		@Autowired
		private ApplicationContext context;

		@Test
		void theSeederIsNotEvenPartOfTheApplication() {
			assertTrue(context.getBeansOfType(DevSamplePuzzle.class).isEmpty());
		}
	}

	@Nested
	@ActiveProfiles("dev")
	class WithTheDevProfile extends PostgresIntegrationTest {

		@Autowired
		private DevSamplePuzzle seeder;
		@Autowired
		private PuzzleDay puzzleDay;
		@Autowired
		private PublishedPuzzles publishedPuzzles;

		private long puzzles() {
			return jdbc.sql("select count(*) from puzzle").query(Long.class).single();
		}

		@Test
		void createsOnePlayablePuzzleForTodayWhenThereIsNone() throws Exception {
			seeder.run(null);

			assertEquals(1, puzzles());
			PublishedPuzzle puzzle = publishedPuzzles.forDate(puzzleDay.today()).orElseThrow();
			assertEquals(5, puzzle.targets().size());
		}

		@Test
		void leavesAnExistingPuzzleForTodayAlone() throws Exception {
			TestPuzzles.insert(jdbc, puzzleDay.today(), "DRAFT");

			seeder.run(null);

			assertEquals(1, puzzles());
		}

		@Test
		void runningTwiceStillMeansOnePuzzle() throws Exception {
			seeder.run(null);
			seeder.run(null);

			assertEquals(1, puzzles());
		}
	}
}
