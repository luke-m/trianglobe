package com.trianglobe.player;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.trianglobe.Concurrently;
import com.trianglobe.PostgresIntegrationTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/** Spec 001 AC 4 and 6: one player per device, even under concurrent first calls. */
class PlayersTest extends PostgresIntegrationTest {

	@Autowired
	private Players players;

	private long playerRows() {
		return jdbc.sql("select count(*) from player").query(Long.class).single();
	}

	@Test
	void anUnknownDeviceBecomesExactlyOneNewPlayer() {
		UUID device = UUID.randomUUID();

		long id = players.idForDevice(device);

		assertEquals(1, playerRows());
		String stored = jdbc.sql("select device_id from player where id = ?").param(id).query(String.class).single();
		assertEquals(device.toString(), stored);
	}

	@Test
	void aKnownDeviceGetsTheSamePlayerAndNothingNewIsWritten() {
		UUID device = UUID.randomUUID();
		long first = players.idForDevice(device);

		long second = players.idForDevice(device);

		assertEquals(first, second);
		assertEquals(1, playerRows());
	}

	// --- lookup only (spec 002 AC 11) -------------------------------------

	@Test
	void lookingUpAKnownDeviceFindsItsPlayer() {
		UUID device = UUID.randomUUID();
		long id = players.idForDevice(device);

		assertEquals(Optional.of(id), players.findIdForDevice(device));
	}

	@Test
	void lookingUpAnUnknownDeviceFindsNothingAndWritesNothing() {
		assertEquals(Optional.empty(), players.findIdForDevice(UUID.randomUUID()));
		assertEquals(0, playerRows());
	}

	@Test
	void differentDevicesAreDifferentPlayers() {
		assertNotEquals(players.idForDevice(UUID.randomUUID()), players.idForDevice(UUID.randomUUID()));
		assertEquals(2, playerRows());
	}

	@RepeatedTest(5)
	void simultaneousFirstCallsFromOneDeviceCreateExactlyOnePlayer() throws Exception {
		UUID device = UUID.randomUUID();

		List<Long> ids = Concurrently.run(8, () -> players.idForDevice(device));

		assertEquals(1, Set.copyOf(ids).size(), "every caller must get the same player id");
		assertEquals(1, playerRows());
	}
}
