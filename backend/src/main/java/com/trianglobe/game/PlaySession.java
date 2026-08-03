package com.trianglobe.game;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregate root for one player's attempt at one puzzle. Every game rule runs
 * through submitGuess — services outside this class never decide hit/miss,
 * budgets, or scores (CLAUDE.md: rules live in the aggregate).
 */
public class PlaySession {

	/** SPEC §2: guesses per session. Tunable, lives only here. */
	public static final int GUESS_BUDGET = 8;

	private final List<Target> targets;
	private final BullseyeRadius bullseyeRadius;
	private final List<Guess> guesses = new ArrayList<>();

	public PlaySession(List<Target> targets, BullseyeRadius bullseyeRadius) {
		this.targets = List.copyOf(targets);
		this.bullseyeRadius = bullseyeRadius;
	}

	public GuessResult submitGuess(GeoPoint point) {
		Distance smallestDistance = new Distance(Double.MAX_VALUE);
		List<Target> unfoundTargets = new ArrayList<>();
		for (Target target : targets) {
			if (!guesses.stream().anyMatch(g -> g.isHit() && java.util.Objects.equals(g.matchedTargetId(), target.id()))) {
				unfoundTargets.add(target);
			}
		}
		for (Target target : unfoundTargets) {
			Distance distanceToTarget = point.distanceTo(target.location());
			if (distanceToTarget.compareTo(smallestDistance) < 0) {
				smallestDistance = distanceToTarget;
			}
			if (bullseyeRadius.contains(distanceToTarget)) {
				guesses.add(new Guess(guesses.size() + 1, point, target.id(), null));
				return new GuessResult.Hit(target, Score.FOUND_TARGET, GUESS_BUDGET - guesses.size());
			}
		}
		
		guesses.add(new Guess(guesses.size() + 1, point, null, smallestDistance));
		return new GuessResult.Miss(smallestDistance, GUESS_BUDGET - guesses.size());
	}
}
