package com.trianglobe.game;

import com.trianglobe.geography.CountryCode;
import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Distance;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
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

	/**
	 * Locks the session row for the rest of the caller's transaction and
	 * returns its puzzle id — but only if the session belongs to this player.
	 *
	 * <p>Two jobs in one statement (spec 002 plan, decisions 1 and 2):
	 * <ul>
	 * <li><b>Authorization:</b> someone else's session and a session that
	 * doesn't exist give the same empty answer, so they cannot be told apart
	 * further up (AC 10: 404 for both).</li>
	 * <li><b>Concurrency:</b> FOR UPDATE makes a second guess on the same
	 * session wait here until the first one commits. Under READ COMMITTED
	 * its next statement — reading the guesses — then sees the first guess,
	 * so seq and budget are always computed from the latest state (AC 9).</li>
	 * </ul>
	 * MANDATORY: outside a transaction the lock would end with the statement
	 * and protect nothing, so that is refused rather than silently allowed.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public Optional<Long> lockOwned(long sessionId, long playerId) {
		return jdbc.sql("select puzzle_id from play_session where id = ? and player_id = ? for update")
				.params(sessionId, playerId)
				.query(Long.class)
				.optional();
	}

	/** Same ownership rule as lockOwned, without a lock: for reading only. */
	@Transactional(readOnly = true)
	public Optional<Long> findOwned(long sessionId, long playerId) {
		return jdbc.sql("select puzzle_id from play_session where id = ? and player_id = ?")
				.params(sessionId, playerId)
				.query(Long.class)
				.optional();
	}

	/**
	 * Stores one more guess. guesses_used is set to the guess's seq rather
	 * than incremented, so the counter can never drift from the guess rows.
	 */
	@Transactional
	public void append(long sessionId, Guess guess) {
		jdbc.sql("""
				insert into guess (session_id, seq, lat, lng, matched_target_id, distance_km,
				                   tap_country, hint_level, hint_area_code)
				values (?, ?, ?, ?, ?, ?, ?, ?, ?)""")
				.params(sessionId, guess.seq(), guess.point().lat(), guess.point().lng(),
						guess.matchedTargetId(),
						guess.distanceToClosestUnfound() == null ? null : guess.distanceToClosestUnfound().km(),
						guess.tapCountry() == null ? null : guess.tapCountry().value(),
						guess.hint() == null ? null : guess.hint().level().name(),
						guess.hint() == null ? null : guess.hint().areaCode())
				.update();
		jdbc.sql("update play_session set guesses_used = ? where id = ?")
				.params(guess.seq(), sessionId)
				.update();
	}

	/**
	 * Marks the session finished. Time and score in one statement: the
	 * session_score_iff_completed constraint allows only both or neither.
	 */
	@Transactional
	public void complete(long sessionId, Instant completedAt, Score score) {
		jdbc.sql("update play_session set completed_at = ?, score = ? where id = ?")
				.params(Timestamp.from(completedAt), score.points(), sessionId)
				.update();
	}

	/** The session's guesses in play order, as the domain knows them. */
	@Transactional(readOnly = true)
	public List<Guess> guessesOf(long sessionId) {
		return jdbc.sql("""
				select seq, lat, lng, matched_target_id, distance_km, tap_country, hint_level, hint_area_code
				from guess where session_id = ? order by seq""")
				.param(sessionId)
				.query((rs, rowNum) -> {
					Long matchedTargetId = rs.getObject("matched_target_id", Long.class);
					Double distanceKm = rs.getObject("distance_km", Double.class);
					String tapCountry = rs.getString("tap_country");
					String hintLevel = rs.getString("hint_level");
					return new Guess(
							rs.getInt("seq"),
							new GeoPoint(rs.getDouble("lat"), rs.getDouble("lng")),
							matchedTargetId,
							distanceKm == null ? null : new Distance(distanceKm),
							hintLevel == null ? null : new Hint(HintLevel.valueOf(hintLevel), rs.getString("hint_area_code")),
							tapCountry == null ? null : new CountryCode(tapCountry));
				})
				.list();
	}
}
