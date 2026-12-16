package com.trianglobe.content;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Spec 001 AC 7: the puzzle day follows the Berlin calendar, whatever zone the
 * server runs in (the EC2 and CI run on UTC — so do these clocks).
 */
class PuzzleDayTest {

	private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

	private static LocalDate todayAt(String utcInstant) {
		Clock utcClock = Clock.fixed(Instant.parse(utcInstant), ZoneOffset.UTC);
		return new PuzzleDay(utcClock, BERLIN).today();
	}

	@Test
	void oneMinuteBeforeBerlinMidnightItIsStillYesterday() {
		// winter: Berlin is UTC+1, so 22:59 UTC is 23:59 in Berlin
		assertEquals(LocalDate.of(2026, 12, 16), todayAt("2026-12-16T22:59:00Z"));
	}

	@Test
	void atBerlinMidnightTheNewDayStartsWhileUtcIsStillOnTheOldDate() {
		assertEquals(LocalDate.of(2026, 12, 17), todayAt("2026-12-16T23:00:00Z"));
	}

	@Test
	void summerTimeShiftsTheBoundaryToTwentyTwoUtc() {
		// summer: Berlin is UTC+2
		assertEquals(LocalDate.of(2026, 7, 15), todayAt("2026-07-15T21:59:00Z"));
		assertEquals(LocalDate.of(2026, 7, 16), todayAt("2026-07-15T22:00:00Z"));
	}
}
