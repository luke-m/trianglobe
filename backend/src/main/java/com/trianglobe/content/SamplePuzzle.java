package com.trianglobe.content;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Makes sure today and tomorrow have a playable puzzle until the admin area
 * (M4) exists: locally since 001, in production since 003. Runs at startup
 * and once a day. Tomorrow is created ahead, so at midnight there is never a
 * moment without a puzzle.
 *
 * <p>Switched by {@code trianglobe.content.sample-puzzle.enabled}, off by
 * default: without the switch this class is never even instantiated.
 * Production and the dev profile switch it on explicitly. Once real content
 * is authored (M4), production switches it off again.
 */
@Component
@ConditionalOnBooleanProperty("trianglobe.content.sample-puzzle.enabled")
class SamplePuzzle implements ApplicationRunner {

	static final String QUESTION = "Locate the five largest French-speaking cities";
	static final String SOURCE_NOTE = "Sample puzzle (city proper populations, approximate)";
	static final double BULLSEYE_RADIUS_KM = 50.0;

	/** countryCode: ISO 3166-1 numeric (spec 006 AC 21). */
	private record Target(String name, double lat, double lng, String countryCode) {
	}

	/** Rank order 1..5. */
	private static final List<Target> TARGETS = List.of(
			new Target("Kinshasa", -4.4419, 15.2663, "180"),
			new Target("Paris", 48.8566, 2.3522, "250"),
			new Target("Abidjan", 5.3600, -4.0083, "384"),
			new Target("Montreal", 45.5017, -73.5673, "124"),
			new Target("Dakar", 14.7167, -17.4677, "686"));

	private final JdbcClient jdbc;
	private final TransactionTemplate transaction;
	private final PuzzleDay puzzleDay;

	SamplePuzzle(JdbcClient jdbc, TransactionTemplate transaction, PuzzleDay puzzleDay) {
		this.jdbc = jdbc;
		this.transaction = transaction;
		this.puzzleDay = puzzleDay;
	}

	@Override
	public void run(ApplicationArguments args) {
		ensureTodayAndTomorrow();
	}

	/**
	 * Once a day, so a long-running instance still has today and tomorrow
	 * covered. The time of day does not matter: tomorrow already exists.
	 */
	@Scheduled(cron = "${trianglobe.content.sample-puzzle.cron}", zone = "${trianglobe.puzzle.time-zone}")
	void topUpDaily() {
		ensureTodayAndTomorrow();
	}

	/** Idempotent: an existing puzzle for a date is never touched, whoever created it. */
	void ensureTodayAndTomorrow() {
		LocalDate today = puzzleDay.today();
		ensure(today);
		ensure(today.plusDays(1));
	}

	/**
	 * One transaction per day: puzzle and targets appear together or not at
	 * all. "on conflict do nothing" lets the database decide who creates the
	 * row: of two simultaneous runs exactly one gets an id back, the other
	 * nothing, and neither fails (no check-then-act race).
	 */
	private void ensure(LocalDate date) {
		transaction.executeWithoutResult(status -> {
			Optional<Long> created = jdbc.sql("""
					insert into puzzle (date, question_text, source_note, as_of_date, bullseye_radius_km, status)
					values (:date, :question, :sourceNote, :date, :radius, :status)
					on conflict (date) do nothing
					returning id""")
					.param("date", date)
					.param("question", QUESTION)
					.param("sourceNote", SOURCE_NOTE)
					.param("radius", BULLSEYE_RADIUS_KM)
					.param("status", PuzzleStatus.PUBLISHED.name())
					.query(Long.class)
					.optional();
			created.ifPresent(this::insertTargets);
		});
	}

	private void insertTargets(long puzzleId) {
		for (int rank = 1; rank <= TARGETS.size(); rank++) {
			Target target = TARGETS.get(rank - 1);
			jdbc.sql("insert into target (puzzle_id, name, lat, lng, rank, country_code) values (?, ?, ?, ?, ?, ?)")
					.params(puzzleId, target.name(), target.lat(), target.lng(), rank, target.countryCode())
					.update();
		}
	}
}
