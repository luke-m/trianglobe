package com.trianglobe.content;

import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.trianglobe.PostgresIntegrationTest;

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
	class WithTheSwitchOn extends PostgresIntegrationTest {

		@Autowired
		private SamplePuzzle seeder;
		@Autowired
		private PuzzleDay puzzleDay;

		record TargetRow(String name, double lat, double lng, int rank) {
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
