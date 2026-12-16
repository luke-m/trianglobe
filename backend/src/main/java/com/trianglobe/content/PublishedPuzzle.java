package com.trianglobe.content;

import java.util.List;

/**
 * Read-only view of a playable puzzle, handed to other packages instead of
 * the JPA entities (ADR 003). Contains the answers — it must never be
 * serialized to a client; the game package turns it into its own snapshot.
 */
public record PublishedPuzzle(long id, String questionText, double bullseyeRadiusKm, List<Target> targets) {

	public PublishedPuzzle {
		targets = List.copyOf(targets);
	}

	public record Target(long id, String name, double lat, double lng, int rank) {
	}
}
