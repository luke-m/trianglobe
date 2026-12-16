package com.trianglobe.game;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Storage for play sessions and their guesses (tables from V3). Plain SQL
 * instead of JPA entities: the aggregate is rebuilt from rows anyway
 * (ADR 003), and the race-safe "insert if absent" has no JPA equivalent.
 */
@Repository
public class PlaySessionStore {

	private final JdbcClient jdbc;

	PlaySessionStore(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The player's session for this puzzle, created if it doesn't exist yet.
	 *
	 * <p>This is where "one attempt per player per puzzle" is guaranteed under
	 * concurrency: the unique (player_id, puzzle_id) constraint makes a second
	 * simultaneous insert wait for the first and then do nothing, and both
	 * callers read back the same row. Nobody sees an error.
	 */
	@Transactional
	public StartedSession startOrGet(long playerId, long puzzleId) {
		int inserted = jdbc.sql("""
				insert into play_session (player_id, puzzle_id) values (?, ?)
				on conflict on constraint session_one_attempt_per_puzzle do nothing""")
				.params(playerId, puzzleId)
				.update();
		long id = jdbc.sql("select id from play_session where player_id = ? and puzzle_id = ?")
				.params(playerId, puzzleId)
				.query(Long.class)
				.single();
		return new StartedSession(id, inserted == 1);
	}

	/** created is true only for the one call whose insert actually happened. */
	public record StartedSession(long id, boolean created) {
	}

	/** The session's guesses in play order, as the domain knows them. */
	@Transactional(readOnly = true)
	public List<Guess> guessesOf(long sessionId) {
		return jdbc.sql("""
				select seq, lat, lng, matched_target_id, distance_km
				from guess where session_id = ? order by seq""")
				.param(sessionId)
				.query((rs, rowNum) -> {
					Long matchedTargetId = rs.getObject("matched_target_id", Long.class);
					Double distanceKm = rs.getObject("distance_km", Double.class);
					return new Guess(
							rs.getInt("seq"),
							new GeoPoint(rs.getDouble("lat"), rs.getDouble("lng")),
							matchedTargetId,
							distanceKm == null ? null : new Distance(distanceKm));
				})
				.list();
	}
}
