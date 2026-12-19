package com.trianglobe.content;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.trianglobe.MutableClock;
import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestClockConfig;
import com.trianglobe.TestPuzzles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Spec 003: the sample puzzle is switched by a property, not a profile. Off is
 * the default; production and the dev profile switch it on (AC 11). Its
 * content is the one local play has used since 001 (AC 12).
 */
class SamplePuzzleTest {

	@Nested
	class WithoutTheSwitch extends PostgresIntegrationTest {

		@Autowired
		private ApplicationContext context;

		@Test
		void theSeederIsNotEvenPartOfTheApplication() {
			assertTrue(context.getBeansOfType(SamplePuzzle.class).isEmpty());
		}
	}

	@Nested
	@TestPropertySource(properties = "trianglobe.content.sample-puzzle.enabled=false")
	class WithTheSwitchOff extends PostgresIntegrationTest {

		@Autowired
		private ApplicationContext context;

		@Test
		void theSeederIsNotEvenPartOfTheApplication() {
			assertTrue(context.getBeansOfType(SamplePuzzle.class).isEmpty());
		}
	}

	@Nested
	@ActiveProfiles("dev")
	class WithTheDevProfile extends PostgresIntegrationTest {

		@Autowired
		private ApplicationContext context;

		@Test
		void theSwitchIsOn() {
			assertFalse(context.getBeansOfType(SamplePuzzle.class).isEmpty());
		}
	}

	@Nested
	@TestPropertySource(properties = "trianglobe.content.sample-puzzle.enabled=true")
	@Import(TestClockConfig.class)
	class WithTheSwitchOn extends PostgresIntegrationTest {

		@Autowired
		private SamplePuzzle seeder;
		@Autowired
		private MutableClock clock;
		@Autowired
		private ScheduledTaskHolder scheduledTasks;
		@Autowired
		private PuzzleDay puzzleDay;

		record TargetRow(String name, double lat, double lng, int rank) {
		}

		private long puzzles() {
			return jdbc.sql("select count(*) from puzzle").query(Long.class).single();
		}

		private long targets() {
			return jdbc.sql("select count(*) from target").query(Long.class).single();
		}

		private String statusOn(LocalDate date) {
			return jdbc.sql("select status from puzzle where date = ?").param(date).query(String.class).single();
		}

		@Test
		void theDailyJobAddsTheNewTomorrowAfterTheDayTurnsOver() {
			clock.set(Instant.parse("2026-12-18T22:59:00Z")); // 23:59 in Berlin
			seeder.topUpDaily();
			clock.set(Instant.parse("2026-12-18T23:01:00Z")); // 00:01 on the 19th in Berlin
			seeder.topUpDaily();

			assertEquals(List.of(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 20)),
					jdbc.sql("select date from puzzle order by date").query(LocalDate.class).list());
			assertEquals(15, targets());
		}

		@Test
		void everySampleCityKnowsItsCountry() {
			seeder.ensureTodayAndTomorrow();

			// spec 006 AC 21: Kinshasa, Paris, Abidjan, Montreal, Dakar
			assertEquals(List.of("180", "250", "384", "124", "686"),
					jdbc.sql("select country_code from target where puzzle_id = (select min(id) from puzzle) order by rank")
							.query(String.class).list());
		}

		@Test
		void theDailyJobIsScheduledByTheConfiguredCronInThePuzzleTimeZone() {
			assertTrue(scheduledTasks.getScheduledTasks().stream()
					.map(ScheduledTask::getTask)
					.filter(CronTask.class::isInstance)
					.map(CronTask.class::cast)
					.anyMatch(task -> task.getExpression().equals("0 0 3 * * *")
							&& task.toString().contains("SamplePuzzle.topUpDaily")));
		}

		@Test
		void startupCreatesPublishedPuzzlesForTodayAndTomorrow() throws Exception {
			seeder.run(null);

			assertEquals(2, puzzles());
			assertEquals(10, targets());
			assertEquals("PUBLISHED", statusOn(puzzleDay.today()));
			assertEquals("PUBLISHED", statusOn(puzzleDay.today().plusDays(1)));
		}

		@Test
		void anExistingPuzzleIsLeftAloneAndOnlyTheMissingDayIsAdded() {
			TestPuzzles.insert(jdbc, puzzleDay.today(), "DRAFT", "Somebody else's question");

			seeder.ensureTodayAndTomorrow();

			assertEquals(2, puzzles());
			assertEquals("DRAFT", statusOn(puzzleDay.today()));
			assertEquals("Somebody else's question", jdbc.sql("select question_text from puzzle where date = ?")
					.param(puzzleDay.today()).query(String.class).single());
			assertEquals(5, jdbc.sql("select count(*) from target t join puzzle p on p.id = t.puzzle_id where p.date = ?")
					.param(puzzleDay.today()).query(Long.class).single());
		}

		@Test
		void runningTwiceStillMeansOnePuzzlePerDay() {
			seeder.ensureTodayAndTomorrow();
			seeder.ensureTodayAndTomorrow();

			assertEquals(2, puzzles());
			assertEquals(10, targets());
		}

		@Test
		void twoRunsAtTheSameMomentStillMeanOnePuzzlePerDay() throws Exception {
			CountDownLatch start = new CountDownLatch(1);
			ExecutorService pool = Executors.newFixedThreadPool(2);
			try {
				Callable<Void> run = () -> {
					start.await();
					seeder.ensureTodayAndTomorrow();
					return null;
				};
				List<Future<Void>> runs = List.of(pool.submit(run), pool.submit(run));
				start.countDown();
				for (Future<Void> each : runs) {
					each.get(); // rethrows if a run failed, e.g. on a unique violation
				}
			} finally {
				pool.shutdownNow();
			}

			assertEquals(2, puzzles());
			assertEquals(10, targets());
		}

		@Test
		void theSamplePuzzleHasTheContentLocalPlayHasAlwaysUsed() throws Exception {
			seeder.run(null);

			var puzzle = jdbc.sql("""
					select question_text, source_note, bullseye_radius_km, status
					from puzzle where date = ?""")
					.param(puzzleDay.today())
					.query((rs, i) -> List.of(rs.getString(1), rs.getString(2),
							rs.getDouble(3), rs.getString(4)))
					.single();
			assertEquals(List.of("Locate the five largest French-speaking cities",
					"Sample puzzle (city proper populations, approximate)", 50.0, "PUBLISHED"), puzzle);

			List<TargetRow> targets = jdbc.sql("""
					select t.name, t.lat, t.lng, t.rank from target t
					join puzzle p on p.id = t.puzzle_id
					where p.date = ? order by t.rank""")
					.param(puzzleDay.today())
					.query(TargetRow.class)
					.list();
			assertEquals(List.of(
					new TargetRow("Kinshasa", -4.4419, 15.2663, 1),
					new TargetRow("Paris", 48.8566, 2.3522, 2),
					new TargetRow("Abidjan", 5.3600, -4.0083, 3),
					new TargetRow("Montreal", 45.5017, -73.5673, 4),
					new TargetRow("Dakar", 14.7167, -17.4677, 5)), targets);
		}
	}
}
