package com.trianglobe.game;

import com.trianglobe.geography.Atlas;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trianglobe.content.PublishedPuzzle;
import com.trianglobe.content.PublishedPuzzles;
import com.trianglobe.player.Players;

/**
 * Use case "show the end result" (spec 002 AC 13–15). Read only, no lock:
 * a finished session never changes again. Whether the reveal may happen is
 * decided by the aggregate.
 */
@Service
public class ResultService {

	private final Players players;
	private final PlaySessionStore sessions;
	private final PublishedPuzzles puzzles;
	private final Atlas atlas;

	ResultService(Players players, PlaySessionStore sessions, PublishedPuzzles puzzles, Atlas atlas) {
		this.atlas = atlas;
		this.players = players;
		this.sessions = sessions;
		this.puzzles = puzzles;
	}

	@Transactional(readOnly = true)
	public Result result(UUID deviceId, long sessionId) {
		long playerId = players.findIdForDevice(deviceId)
				.orElseThrow(() -> new SessionNotFoundException(sessionId));
		long puzzleId = sessions.findOwned(sessionId, playerId)
				.orElseThrow(() -> new SessionNotFoundException(sessionId));
		PublishedPuzzle puzzle = puzzles.byId(puzzleId).orElseThrow();

		PlaySession session = PlaySessionFactory.restore(puzzle, sessions.guessesOf(sessionId), atlas);
		return new Result(sessionId, puzzle.questionText(), session.reveal());
	}

	public record Result(long sessionId, String questionText, Reveal reveal) {
	}
}
