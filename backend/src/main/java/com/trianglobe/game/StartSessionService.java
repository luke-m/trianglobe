package com.trianglobe.game;

import com.trianglobe.geography.Atlas;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.trianglobe.content.PublishedPuzzle;
import com.trianglobe.content.PublishedPuzzles;
import com.trianglobe.content.PuzzleDay;
import com.trianglobe.player.Players;

/**
 * Use case "start today's session" (spec 001). Thin by design: load, delegate,
 * store — every game number in the answer comes from the aggregate.
 */
@Service
public class StartSessionService {

	private final PuzzleDay puzzleDay;
	private final PublishedPuzzles publishedPuzzles;
	private final Players players;
	private final PlaySessionStore sessions;
	private final Atlas atlas;

	StartSessionService(PuzzleDay puzzleDay, PublishedPuzzles publishedPuzzles, Players players,
			PlaySessionStore sessions, Atlas atlas) {
		this.atlas = atlas;
		this.puzzleDay = puzzleDay;
		this.publishedPuzzles = publishedPuzzles;
		this.players = players;
		this.sessions = sessions;
	}

	/**
	 * Order matters (AC 8): the puzzle is looked up BEFORE anything is
	 * written, so "no puzzle today" leaves no player or session behind. One
	 * transaction covers both writes.
	 */
	@Transactional
	public Started start(UUID deviceId) {
		PublishedPuzzle puzzle = publishedPuzzles.forDate(puzzleDay.today())
				.orElseThrow(() -> new NoPuzzleTodayException(puzzleDay.today()));

		long playerId = players.idForDevice(deviceId);
		PlaySessionStore.StartedSession stored = sessions.startOrGet(playerId, puzzle.id());
		PlaySession session = PlaySessionFactory.restore(puzzle, sessions.guessesOf(stored.id()), atlas);

		return new Started(stored.id(), stored.created(), puzzle, session);
	}

	/**
	 * Result of a start. Holds the puzzle WITH its answers — internal only; the
	 * controller picks the few fields a client may see.
	 */
	public record Started(long sessionId, boolean created, PublishedPuzzle puzzle, PlaySession session) {
	}
}
