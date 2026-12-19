package com.trianglobe;

import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Writes puzzle fixtures straight into the tables, bypassing application
 * code — so a test of the read side can't be fooled by a bug in a write side.
 * Target names and coordinates are deliberately distinctive: the leak test
 * searches responses for them.
 */
public final class TestPuzzles {

	public static final String QUESTION = "Locate the five largest French-speaking cities";

	/** Name, lat, lng — listed in rank order 1..5. */
	public static final List<FixtureTarget> TARGETS = List.of(
			new FixtureTarget("Paris", 48.8566, 2.3522, "250"),
			new FixtureTarget("Kinshasa", -4.4419, 15.2663, "180"),
			new FixtureTarget("Montreal", 45.5017, -73.5673, "124"),
			new FixtureTarget("Abidjan", 5.3600, -4.0083, "384"),
			new FixtureTarget("Casablanca", 33.5731, -7.5898, "504"));

	public static final double BULLSEYE_RADIUS_KM = 50.0;

	/** countryCode: ISO 3166-1 numeric (spec 006). */
	public record FixtureTarget(String name, double lat, double lng, String countryCode) {
	}

	private TestPuzzles() {
	}

	/** Inserts a puzzle with the five fixture targets; returns the puzzle id. */
	public static long insert(JdbcClient jdbc, LocalDate date, String status) {
		return insert(jdbc, date, status, QUESTION);
	}

	public static long insert(JdbcClient jdbc, LocalDate date, String status, String question) {
		long puzzleId = jdbc.sql("""
				insert into puzzle (date, question_text, source_note, as_of_date, bullseye_radius_km, status)
				values (?, ?, 'test fixture', ?, ?, ?)
				returning id""")
				.params(date, question, date, BULLSEYE_RADIUS_KM, status)
				.query(Long.class)
				.single();
		// insert in reverse rank order, so a test proves the read side sorts
		// by rank instead of relying on insertion order
		for (int rank = TARGETS.size(); rank >= 1; rank--) {
			FixtureTarget target = TARGETS.get(rank - 1);
			jdbc.sql("insert into target (puzzle_id, name, lat, lng, rank, country_code) values (?, ?, ?, ?, ?, ?)")
					.params(puzzleId, target.name(), target.lat(), target.lng(), rank, target.countryCode())
					.update();
		}
		return puzzleId;
	}
}
