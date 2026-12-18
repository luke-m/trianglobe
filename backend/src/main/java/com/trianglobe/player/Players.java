package com.trianglobe.player;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Player identity in M1: a client-generated device id, one player row per
 * device (SPEC §6). JWT replaces the header in M3; the row stays the same.
 */
@Service
public class Players {

	private final JdbcClient jdbc;

	Players(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * The player for this device, created on first sight.
	 *
	 * <p>Race-safe by letting Postgres decide: two simultaneous first calls
	 * both attempt the insert, the unique index on device_id makes the second
	 * wait for the first to commit and then do nothing, and both read the one
	 * row that exists. No error surfaces to either caller. Native SQL because
	 * JPA has no portable "insert if absent".
	 */
	@Transactional
	public long idForDevice(UUID deviceId) {
		String device = deviceId.toString();
		jdbc.sql("insert into player (device_id) values (?) on conflict (device_id) do nothing")
				.param(device)
				.update();
		return jdbc.sql("select id from player where device_id = ?")
				.param(device)
				.query(Long.class)
				.single();
	}

	/** The player for this device if there is one — never creates one (spec 002 AC 11). */
	@Transactional(readOnly = true)
	public Optional<Long> findIdForDevice(UUID deviceId) {
		return jdbc.sql("select id from player where device_id = ?")
				.param(deviceId.toString())
				.query(Long.class)
				.optional();
	}
}
