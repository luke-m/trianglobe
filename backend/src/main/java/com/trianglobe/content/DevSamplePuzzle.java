package com.trianglobe.content;

import java.time.LocalDate;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * LOCAL DEVELOPMENT ONLY: makes sure today has a playable puzzle, so the game
 * flow can be tried before the admin area exists (spec 001 AC 12).
 *
 * <p>The @Profile guard is the whole safety story: production starts without
 * a profile, so this class is never even instantiated there. If it ever ran
 * in production it would publish a fake puzzle for real players.
 */
@Component
@Profile("dev")
class DevSamplePuzzle implements ApplicationRunner {

	private final PuzzleRepository puzzles;
	private final PuzzleDay puzzleDay;

	DevSamplePuzzle(PuzzleRepository puzzles, PuzzleDay puzzleDay) {
		this.puzzles = puzzles;
		this.puzzleDay = puzzleDay;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		LocalDate today = puzzleDay.today();
		if (puzzles.existsByDate(today)) {
			return;
		}
		PuzzleEntity puzzle = new PuzzleEntity(today,
				"Locate the five largest French-speaking cities",
				"Sample puzzle for local development (city proper populations, approximate)",
				today, 50.0, PuzzleStatus.PUBLISHED);
		puzzle.addTarget("Kinshasa", -4.4419, 15.2663, 1);
		puzzle.addTarget("Paris", 48.8566, 2.3522, 2);
		puzzle.addTarget("Abidjan", 5.3600, -4.0083, 3);
		puzzle.addTarget("Montreal", 45.5017, -73.5673, 4);
		puzzle.addTarget("Dakar", 14.7167, -17.4677, 5);
		puzzles.save(puzzle);
	}
}
