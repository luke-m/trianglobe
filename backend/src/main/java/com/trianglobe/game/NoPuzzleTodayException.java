package com.trianglobe.game;

import java.time.LocalDate;

/** There is no PUBLISHED puzzle for today: nothing can be played (spec 001 AC 8, 10). */
public class NoPuzzleTodayException extends RuntimeException {

	public NoPuzzleTodayException(LocalDate day) {
		super("no published puzzle for " + day);
	}
}
