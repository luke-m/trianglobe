package com.trianglobe.content;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Which calendar day's puzzle is live right now. SPEC §2: the day boundary is
 * midnight in the puzzle time zone (Europe/Berlin), never the server's own
 * zone — the production host and CI both run on UTC.
 *
 * <p>Code asks this class for "today" instead of calling LocalDate.now(), so
 * tests can pin the clock to either side of midnight.
 */
@Component
public class PuzzleDay {

	private final Clock clock;
	private final ZoneId puzzleZone;

	public PuzzleDay(Clock clock, @Value("${trianglobe.puzzle.time-zone}") ZoneId puzzleZone) {
		this.clock = clock;
		this.puzzleZone = puzzleZone;
	}

	public LocalDate today() {
		return LocalDate.now(clock.withZone(puzzleZone));
	}
}
