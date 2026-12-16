package com.trianglobe.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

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
		if (targets.isEmpty()) {
			// otherwise isCompleted() is vacuously true and the session is over
			// before the first tap: "all targets found" holds for no targets
			throw new IllegalArgumentException("a session needs at least one target");
		}
		this.targets = List.copyOf(targets);
		this.bullseyeRadius = bullseyeRadius;
	}

	/**
	 * Rebuilds a session from its stored guesses (ADR 003: the domain is
	 * reloaded from storage on every request). The history is checked against
	 * the same rules submitGuess enforces, so stored data no real game could
	 * have produced — a ninth guess, a target found twice, a hit on a foreign
	 * target — fails loudly here instead of turning into wrong game behaviour.
	 *
	 * <p>Stored miss distances are taken as recorded, not recomputed: they are
	 * what the player was shown.
	 */
	public static PlaySession restore(List<Target> targets, BullseyeRadius bullseyeRadius, List<Guess> storedGuesses) {
		PlaySession session = new PlaySession(targets, bullseyeRadius);
		Set<Long> targetIds = targets.stream().map(Target::id).collect(Collectors.toUnmodifiableSet());

		for (Guess guess : storedGuesses) {
			if (session.isCompleted()) {
				throw new IllegalArgumentException(
						"stored guess " + guess.seq() + " comes after the session was already completed");
			}
			if (guess.seq() != session.guesses.size() + 1) {
				throw new IllegalArgumentException(
						"stored guesses out of sequence: expected " + (session.guesses.size() + 1) + ", got " + guess.seq());
			}
			if (guess.isHit()) {
				if (!targetIds.contains(guess.matchedTargetId())) {
					throw new IllegalArgumentException(
							"stored hit on target " + guess.matchedTargetId() + " which is not part of this puzzle");
				}
				if (session.foundTargetIds().contains(guess.matchedTargetId())) {
					throw new IllegalArgumentException(
							"stored hit on target " + guess.matchedTargetId() + " which was already found");
				}
			}
			session.guesses.add(guess);
		}
		return session;
	}

	/** Every guess so far, in order. Read-only: only submitGuess adds guesses. */
	public List<Guess> guesses() {
		return Collections.unmodifiableList(guesses);
	}

	/**
	 * Guesses the player can still make. Zero once the session is completed,
	 * even if budget is left over — leftover budget counts towards the score
	 * but can no longer be played (spec 001 AC 11).
	 */
	public int guessesRemaining() {
		return isCompleted() ? 0 : GUESS_BUDGET - guesses.size();
	}

	/**
	 * SPEC §2: the session ends when every target is found OR the guess budget
	 * is spent. Both endings are one state to the outside world — the result
	 * screen does not care which of the two stopped the session.
	 */
	public boolean isCompleted() {
		return foundTargetIds().size() == targets.size() || guesses.size() >= GUESS_BUDGET;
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
		Score foundTargets = Score.FOUND_TARGET.times(foundTargetIds().size());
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

		List<Target> unfound = unfoundTargets();

		// Lowest rank wins when two targets share one bullseye: the list is
		// rank-ordered and findFirst keeps that order.
		Optional<Target> struck = unfound.stream()
				.filter(target -> bullseyeRadius.contains(point.distanceTo(target.location())))
				.findFirst();

		if (struck.isPresent()) {
			Target target = struck.get();
			guesses.add(new Guess(guesses.size() + 1, point, target.id(), null));
			return new GuessResult.Hit(target, Score.FOUND_TARGET, GUESS_BUDGET - guesses.size());
		}

		// orElseThrow documents an invariant rather than handling a case: an
		// incomplete session always has at least one unfound target left.
		Distance toClosestUnfound = unfound.stream()
				.map(target -> point.distanceTo(target.location()))
				.min(Comparator.naturalOrder())
				.orElseThrow();

		guesses.add(new Guess(guesses.size() + 1, point, null, toClosestUnfound));
		return new GuessResult.Miss(toClosestUnfound, GUESS_BUDGET - guesses.size());
	}

	/**
	 * Single source of truth for "what has been found". A hit always carries a
	 * target id (the Guess invariant), so no null ever reaches the set.
	 */
	private Set<Long> foundTargetIds() {
		return guesses.stream()
				.filter(Guess::isHit)
				.map(Guess::matchedTargetId)
				.collect(Collectors.toUnmodifiableSet());
	}

	/** The only targets a guess may ever match (SPEC §2). */
	private List<Target> unfoundTargets() {
		Set<Long> found = foundTargetIds();
		return targets.stream()
				.filter(target -> !found.contains(target.id()))
				.toList();
	}
}
