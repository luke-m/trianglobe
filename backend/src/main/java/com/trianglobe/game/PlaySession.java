package com.trianglobe.game;

import com.trianglobe.geography.CountryCode;
import com.trianglobe.geography.Distance;
import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Place;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
	 * <p>Stored hints are taken as recorded, not recomputed: they are what the
	 * player was shown, even if border data changes later (spec 006 AC 9).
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
	 * Budget not yet spent. A session finished by finding every target keeps
	 * its leftover guesses here (spec 002 Q1): they count towards the score,
	 * and whether more guesses are accepted is isCompleted()'s answer, not
	 * this number's.
	 */
	public int guessesRemaining() {
		return GUESS_BUDGET - guesses.size();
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
	 * Final score (SPEC §2, spec 006): 100 per found target, 25 per unfound
	 * target whose country a miss landed in, 25 per unused guess. Only
	 * available once the session is over — the Java twin of play_session's
	 * session_score_iff_completed constraint, which says a score exists
	 * exactly when completed_at does.
	 *
	 * <p>Note the budget ending needs no special case: spending every guess
	 * leaves zero unused ones, so the bonus term collapses to zero by itself.
	 */
	public Score score() {
		return scoreBreakdown().total();
	}

	/** How the final score is made up; finished sessions only, like score(). */
	public ScoreBreakdown scoreBreakdown() {
		if (!isCompleted()) {
			throw new SessionNotFinishedException(guesses.size());
		}
		// the budget ending needs no special case: spending every guess
		// leaves zero unused ones, so the bonus collapses to zero by itself
		return new ScoreBreakdown(foundTargetIds().size(), rightCountryTargetIds().size(), guessesRemaining());
	}

	/**
	 * Every target, every guess and the score (spec 002 AC 13). SERVER-
	 * AUTHORITATIVE: this is the only way unfound targets leave the aggregate,
	 * so the guard sits here, not in a controller (AC 14).
	 */
	public Reveal reveal() {
		if (!isCompleted()) {
			throw new SessionNotFinishedException(guesses.size());
		}
		Map<Long, Integer> foundBy = guesses.stream()
				.filter(Guess::isHit)
				.collect(Collectors.toMap(Guess::matchedTargetId, Guess::seq));
		Set<Long> rightCountry = rightCountryTargetIds();
		List<Reveal.RevealedTarget> revealed = targets.stream()
				.map(target -> new Reveal.RevealedTarget(target, foundBy.get(target.id()),
						rightCountry.contains(target.id())))
				.toList();
		return new Reveal(revealed, history(), scoreBreakdown());
	}

	/**
	 * The guesses so far as the player saw them (spec 002 AC 16). Safe while
	 * running: a hit names only the target it found, a miss only its hint.
	 */
	public List<PlayedGuess> history() {
		return guesses.stream()
				.<PlayedGuess>map(guess -> guess.isHit()
						? new PlayedGuess.Hit(guess.seq(), guess.point(), targetById(guess.matchedTargetId()))
						: new PlayedGuess.Miss(guess.seq(), guess.point(), guess.hint()))
				.toList();
	}

	private Target targetById(long id) {
		// restore() already rejected hits on foreign targets, so this holds
		return targets.stream().filter(target -> target.id() == id).findFirst().orElseThrow();
	}

	/**
	 * Plays one tap. tapPlace is where the tap lies (country, region,
	 * continent), looked up by the caller from the border data: a fact about
	 * the world, like the clock. Every RULE about it — hit or miss, which hint,
	 * what it is worth — is decided here.
	 */
	public GuessResult submitGuess(GeoPoint point, Place tapPlace) {
		// The guess budget and the completion rule are enforced HERE, before
		// anything else: no caller can spend a ninth guess or play on after
		// the last target fell.
		if (isCompleted()) {
			throw new SessionFinishedException();
		}

		List<Target> unfound = unfoundTargets();

		// SPEC §2: when a tap lies inside several bullseyes, the closest
		// target is found — decided here, never by the order targets arrive in.
		// Countries play no part: a bullseye can cross a border (spec 006 AC 6).
		Optional<Target> struck = unfound.stream()
				.filter(target -> bullseyeRadius.contains(point.distanceTo(target.location())))
				.min(Comparator.comparing((Target target) -> point.distanceTo(target.location())));

		if (struck.isPresent()) {
			Target target = struck.get();
			guesses.add(new Guess(guesses.size() + 1, point, target.id(), null, null, tapPlace.country()));
			return new GuessResult.Hit(guesses.size(), target, Score.FOUND_TARGET, guessesRemaining());
		}

		// Stored, never shown (spec 006 AC 11). orElseThrow documents an
		// invariant: an incomplete session always has an unfound target left.
		Distance toClosestUnfound = unfound.stream()
				.map(target -> point.distanceTo(target.location()))
				.min(Comparator.naturalOrder())
				.orElseThrow();

		Hint hint = hintFor(tapPlace, unfound);
		guesses.add(new Guess(guesses.size() + 1, point, null, toClosestUnfound, hint, tapPlace.country()));
		return new GuessResult.Miss(guesses.size(), hint, guessesRemaining());
	}

	/**
	 * Spec 006 AC 1–5: the most specific area the tap shares with ANY unfound
	 * target. Which target that is stays unsaid — the hint names the area only.
	 */
	private static Hint hintFor(Place tap, List<Target> unfound) {
		if (unfound.stream().anyMatch(target -> target.place().sameCountryAs(tap))) {
			return new Hint(HintLevel.COUNTRY, tap.country().value());
		}
		if (unfound.stream().anyMatch(target -> target.place().sameRegionAs(tap))) {
			return new Hint(HintLevel.REGION, tap.region().code());
		}
		if (unfound.stream().anyMatch(target -> target.place().sameContinentAs(tap))) {
			return new Hint(HintLevel.CONTINENT, tap.continent().code());
		}
		return Hint.COLD;
	}

	/**
	 * Spec 006 AC 18 (Q13): unfound targets in whose country at least one MISS
	 * landed, at any point of the round — the order of play does not matter.
	 * Hits do not count: they found what they were aimed at.
	 */
	private Set<Long> rightCountryTargetIds() {
		Set<CountryCode> missedIn = guesses.stream()
				.filter(guess -> !guess.isHit())
				.map(Guess::tapCountry)
				.filter(Objects::nonNull)
				.collect(Collectors.toUnmodifiableSet());
		return unfoundTargets().stream()
				.filter(target -> target.place().country() != null && missedIn.contains(target.place().country()))
				.map(Target::id)
				.collect(Collectors.toUnmodifiableSet());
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
