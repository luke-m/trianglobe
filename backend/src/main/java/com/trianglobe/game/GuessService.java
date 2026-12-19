package com.trianglobe.game;

import com.trianglobe.geography.Atlas;
import com.trianglobe.geography.GeoPoint;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trianglobe.content.PublishedPuzzle;
import com.trianglobe.content.PublishedPuzzles;
import com.trianglobe.player.Players;

/**
 * Use case "submit a guess" (spec 002). Load, delegate, store: whether the
 * tap hits, what it costs and whether the session is over is decided by the
 * aggregate alone.
 */
@Service
public class GuessService {

	private final Players players;
	private final PlaySessionStore sessions;
	private final PublishedPuzzles puzzles;
	private final Clock clock;
	private final Atlas atlas;

	GuessService(Players players, PlaySessionStore sessions, PublishedPuzzles puzzles, Clock clock, Atlas atlas) {
		this.players = players;
		this.sessions = sessions;
		this.puzzles = puzzles;
		this.clock = clock;
		this.atlas = atlas;
	}

	/**
	 * One transaction from lock to commit. The lock comes first, so everything
	 * after it — reading the guesses, evaluating, writing — happens for one
	 * guess at a time per session (AC 9). An unknown device is a lookup miss,
	 * never a new player (AC 11).
	 */
	@Transactional
	public Guessed guess(UUID deviceId, long sessionId, GeoPoint point) {
		long playerId = players.findIdForDevice(deviceId)
				.orElseThrow(() -> new SessionNotFoundException(sessionId));
		long puzzleId = sessions.lockOwned(sessionId, playerId)
				.orElseThrow(() -> new SessionNotFoundException(sessionId));
		// the foreign key guarantees the puzzle exists while the session does
		PublishedPuzzle puzzle = puzzles.byId(puzzleId).orElseThrow();

		PlaySession session = PlaySessionFactory.restore(puzzle, sessions.guessesOf(sessionId), atlas);
		// where the tap lies is a lookup, not a rule: the aggregate decides what it means
		GuessResult result = session.submitGuess(point, atlas.placeOf(point));

		sessions.append(sessionId, session.guesses().getLast());
		if (session.isCompleted()) {
			sessions.complete(sessionId, clock.instant(), session.score());
		}
		return new Guessed(result, session.isCompleted());
	}

	/** The aggregate's answer plus whether this guess ended the session. */
	public record Guessed(GuessResult result, boolean completed) {
	}
}
