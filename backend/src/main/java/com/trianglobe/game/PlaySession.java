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

	/**
	 * SPEC §2: the session ends when every target is found OR the guess budget
	 * is spent. Both endings are one state to the outside world — the result
	 * screen does not care which of the two stopped the session.
	 */
	public boolean isCompleted() {
		return foundTargetCount() == targets.size() || guesses.size() >= GUESS_BUDGET;
	}

	/**
	 * Final score (SPEC §2): 100 per found target, 25 per unused guess. Only
	 * available once the session is over — the Java twin of play_session's
	 * session_score_iff_completed constraint, which says a score exists
	 * exactly when completed_at does.
	 *
	 * <p>Note the budget ending needs no special case: spending every guess
	 * leaves zero unused ones, so the bonus term collapses to zero by itself.
	 */
	public Score score() {
		if (!isCompleted()) {
			throw new IllegalStateException(
					"score is final only once the session is completed; "
							+ guesses.size() + " of " + GUESS_BUDGET + " guesses used");
		}
		Score foundTargets = Score.FOUND_TARGET.times(foundTargetCount());
		Score unusedGuesses = Score.UNUSED_GUESS_BONUS.times(GUESS_BUDGET - guesses.size());
		return foundTargets.plus(unusedGuesses);
	}

	public GuessResult submitGuess(GeoPoint point) {
		// The guess budget and the completion rule are enforced HERE, before
		// anything else: no caller can spend a ninth guess or play on after
		// the last target fell.
		if (isCompleted()) {
			throw new IllegalStateException("session is completed; no further guesses accepted");
		}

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

	/**
	 * A target can never be hit twice (submitGuess matches unfound targets
	 * only), so counting hit guesses counts found targets.
	 */
	private int foundTargetCount() {
		return (int) guesses.stream().filter(Guess::isHit).count();
	}
}
