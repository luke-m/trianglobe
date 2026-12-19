package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;

import java.util.List;

import com.trianglobe.content.PublishedPuzzle;

/**
 * Turns content's puzzle view into the game's own snapshot (ADR 003) and
 * builds the aggregate from it — the only place the two packages meet.
 */
final class PlaySessionFactory {

	private PlaySessionFactory() {
	}

	static PlaySession fresh(PublishedPuzzle puzzle) {
		return new PlaySession(targetsOf(puzzle), radiusOf(puzzle));
	}

	static PlaySession restore(PublishedPuzzle puzzle, List<Guess> storedGuesses) {
		return PlaySession.restore(targetsOf(puzzle), radiusOf(puzzle), storedGuesses);
	}

	private static List<Target> targetsOf(PublishedPuzzle puzzle) {
		return puzzle.targets().stream()
				.map(t -> new Target(t.id(), t.name(), new GeoPoint(t.lat(), t.lng()), t.rank()))
				.toList();
	}

	private static BullseyeRadius radiusOf(PublishedPuzzle puzzle) {
		return new BullseyeRadius(puzzle.bullseyeRadiusKm());
	}
}
