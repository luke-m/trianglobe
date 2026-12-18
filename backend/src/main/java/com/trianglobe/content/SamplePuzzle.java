package com.trianglobe.content;

import java.time.LocalDate;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes sure today has a playable puzzle until the admin area (M4) exists:
 * locally since 001, in production since 003.
 *
 * <p>Switched by {@code trianglobe.content.sample-puzzle.enabled}, off by
 * default: without the switch this class is never even instantiated.
 * Production and the dev profile switch it on explicitly. Once real content
 * is authored (M4), production switches it off again.
 */
@Component
@ConditionalOnBooleanProperty("trianglobe.content.sample-puzzle.enabled")
class SamplePuzzle implements ApplicationRunner {

	private final PuzzleRepository puzzles;
	private final PuzzleDay puzzleDay;

	SamplePuzzle(PuzzleRepository puzzles, PuzzleDay puzzleDay) {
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
				"Sample puzzle (city proper populations, approximate)",
				today, 50.0, PuzzleStatus.PUBLISHED);
		puzzle.addTarget("Kinshasa", -4.4419, 15.2663, 1);
		puzzle.addTarget("Paris", 48.8566, 2.3522, 2);
		puzzle.addTarget("Abidjan", 5.3600, -4.0083, 3);
		puzzle.addTarget("Montreal", 45.5017, -73.5673, 4);
		puzzle.addTarget("Dakar", 14.7167, -17.4677, 5);
		puzzles.save(puzzle);
	}
}
