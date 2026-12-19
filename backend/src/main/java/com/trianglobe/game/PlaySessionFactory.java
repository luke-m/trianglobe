package com.trianglobe.game;

import com.trianglobe.geography.Atlas;
import com.trianglobe.geography.CountryCode;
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

	static PlaySession fresh(PublishedPuzzle puzzle, Atlas atlas) {
		return new PlaySession(targetsOf(puzzle, atlas), radiusOf(puzzle));
	}

	static PlaySession restore(PublishedPuzzle puzzle, List<Guess> storedGuesses, Atlas atlas) {
		return PlaySession.restore(targetsOf(puzzle, atlas), radiusOf(puzzle), storedGuesses);
	}

	/** Each target's region and continent follow from its stored country (spec 006 AC 21). */
	private static List<Target> targetsOf(PublishedPuzzle puzzle, Atlas atlas) {
		return puzzle.targets().stream()
				.map(t -> new Target(t.id(), t.name(), new GeoPoint(t.lat(), t.lng()), t.rank(),
						atlas.placeOf(new CountryCode(t.countryCode()))))
				.toList();
	}

	private static BullseyeRadius radiusOf(PublishedPuzzle puzzle) {
		return new BullseyeRadius(puzzle.bullseyeRadiusKm());
	}
}
