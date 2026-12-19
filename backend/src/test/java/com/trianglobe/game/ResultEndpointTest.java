package com.trianglobe.game;

import java.time.Instant;
import java.time.LocalDate;
import java.util.TreeSet;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.trianglobe.MutableClock;
import com.trianglobe.PostgresIntegrationTest;
import com.trianglobe.TestClockConfig;
import com.trianglobe.TestPuzzles;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 002 AC 13–15: the end reveal, only for your own finished session. */
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class ResultEndpointTest extends PostgresIntegrationTest {

	private static final Instant NOON_BERLIN = Instant.parse("2026-12-16T11:00:00Z");
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);
	private static final String FAR_AWAY = "{\"lat\": -60, \"lng\": -150}";

	@Autowired
	private MockMvc mvc;
	@Autowired
	private MutableClock clock;

	private final ObjectMapper json = new ObjectMapper();

	private UUID device;
	private long sessionId;

	@BeforeEach
	void aStartedSession() throws Exception {
		clock.set(NOON_BERLIN);
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");
		device = UUID.randomUUID();
		sessionId = startSession(device);
	}

	private long startSession(UUID deviceId) throws Exception {
		String body = mvc.perform(post("/api/sessions").header("X-Device-Id", deviceId.toString()))
				.andReturn().getResponse().getContentAsString();
		return json.readTree(body).get("sessionId").asLong();
	}

	private void guess(String body) throws Exception {
		mvc.perform(post("/api/sessions/" + sessionId + "/guesses")
						.header("X-Device-Id", device.toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content(body))
				.andExpect(status().isOk());
	}

	private void guessTarget(int rank) throws Exception {
		TestPuzzles.FixtureTarget target = TestPuzzles.TARGETS.get(rank - 1);
		guess("{\"lat\": " + target.lat() + ", \"lng\": " + target.lng() + "}");
	}

	private ResultActions result(String deviceId, String sessionPath) throws Exception {
		var request = get("/api/sessions/" + sessionPath + "/result");
		if (deviceId != null) {
			request = request.header("X-Device-Id", deviceId);
		}
		return mvc.perform(request);
	}

	private ResultActions ownResult() throws Exception {
		return result(device.toString(), Long.toString(sessionId));
	}

	private String body(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

	// AC 13
	@Test
	void aSessionWonWithGuessesToSpareRevealsEverythingAndTheMaximumScore() throws Exception {
		for (int rank = 5; rank >= 1; rank--) {
			guessTarget(rank);
		}

		ownResult()
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sessionId").value(sessionId))
				.andExpect(jsonPath("$.questionText").value(TestPuzzles.QUESTION))
				.andExpect(jsonPath("$.targets.length()").value(5))
				.andExpect(jsonPath("$.targets[0].name").value("Paris"))
				.andExpect(jsonPath("$.targets[0].rank").value(1))
				.andExpect(jsonPath("$.targets[0].lat").value(48.8566))
				.andExpect(jsonPath("$.targets[0].lng").value(2.3522))
				.andExpect(jsonPath("$.targets[0].found").value(true))
				.andExpect(jsonPath("$.targets[0].foundByGuess").value(5))
				.andExpect(jsonPath("$.targets[4].name").value("Casablanca"))
				.andExpect(jsonPath("$.targets[4].foundByGuess").value(1))
				.andExpect(jsonPath("$.guesses.length()").value(5))
				.andExpect(jsonPath("$.guesses[0].seq").value(1))
				.andExpect(jsonPath("$.guesses[0].result").value("HIT"))
				.andExpect(jsonPath("$.guesses[0].targetName").value("Casablanca"))
				.andExpect(jsonPath("$.score.targetsFound").value(5))
				.andExpect(jsonPath("$.score.unusedGuesses").value(3))
				.andExpect(jsonPath("$.score.pointsForTargets").value(500))
				.andExpect(jsonPath("$.score.pointsForUnusedGuesses").value(75))
				.andExpect(jsonPath("$.score.total").value(575));
	}

	@Test
	void aSessionLostOnTheBudgetShowsUnfoundTargetsAndMissesToo() throws Exception {
		guessTarget(3);
		for (int i = 0; i < 7; i++) {
			guess(FAR_AWAY);
		}

		String body = body(ownResult()
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets[0].name").value("Paris"))
				.andExpect(jsonPath("$.targets[0].found").value(false))
				.andExpect(jsonPath("$.targets[0].foundByGuess").doesNotExist())
				.andExpect(jsonPath("$.targets[2].found").value(true))
				.andExpect(jsonPath("$.targets[2].foundByGuess").value(1))
				.andExpect(jsonPath("$.guesses.length()").value(8))
				.andExpect(jsonPath("$.guesses[1].result").value("MISS"))
				.andExpect(jsonPath("$.guesses[1].lat").value(-60.0))
				.andExpect(jsonPath("$.guesses[1].lng").value(-150.0))
				.andExpect(jsonPath("$.guesses[1].hint.level").value("NONE"))
				.andExpect(jsonPath("$.guesses[1].distanceKm").doesNotExist())
				.andExpect(jsonPath("$.score.total").value(100)));
		assertFalse(body.contains("distanceKm"), "spec 006 AC 11: no distance in the result");

		int storedScore = jdbc.sql("select score from play_session where id = ?").param(sessionId)
				.query(Integer.class).single();
		assertEquals(storedScore, json.readTree(body).get("score").get("total").asInt(),
				"the revealed total must be the stored score");
	}

	// spec 006 AC 18-19: a miss in France while Paris stays unfound earns 25
	@Test
	void anUnfoundTargetWhoseCountryWasTappedShowsItsPartialPoints() throws Exception {
		guess("{\"lat\": 43.2965, \"lng\": 5.3698}"); // Marseille, France
		for (int i = 0; i < 7; i++) {
			guess(FAR_AWAY);
		}

		ownResult()
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targets[0].name").value("Paris"))
				.andExpect(jsonPath("$.targets[0].found").value(false))
				.andExpect(jsonPath("$.targets[0].rightCountry").value(true))
				.andExpect(jsonPath("$.targets[1].rightCountry").value(false))
				.andExpect(jsonPath("$.score.targetsFound").value(0))
				.andExpect(jsonPath("$.score.targetsInRightCountry").value(1))
				.andExpect(jsonPath("$.score.pointsForRightCountry").value(25))
				.andExpect(jsonPath("$.score.total").value(25));

		assertEquals(25, jdbc.sql("select score from play_session where id = ?").param(sessionId)
				.query(Integer.class).single());
	}

	// AC 14
	@Test
	void anUnfinishedSessionIsA409AndRevealsNothing() throws Exception {
		guessTarget(1);
		guess(FAR_AWAY);

		String body = body(ownResult()
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)));

		assertEquals(new TreeSet<>(GuessEndpointTest.PROBLEM_FIELDS),
				GuessEndpointTest.allFieldNames(json.readTree(body)));
		for (TestPuzzles.FixtureTarget target : TestPuzzles.TARGETS) {
			assertFalse(body.contains(target.name()), "leaks " + target.name());
		}
	}

	@Test
	void aFreshSessionIsA409() throws Exception {
		ownResult().andExpect(status().isConflict());
	}

	// AC 15
	@Test
	void someoneElsesResultAndAnUnknownSessionGetTheSame404() throws Exception {
		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			guess(FAR_AWAY);
		}
		UUID otherDevice = UUID.randomUUID();
		startSession(otherDevice);

		String foreign = body(result(otherDevice.toString(), Long.toString(sessionId))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)));
		String unknown = body(result(otherDevice.toString(), "999999").andExpect(status().isNotFound()));

		assertEquals(withoutInstance(foreign), withoutInstance(unknown));
		assertFalse(foreign.contains("Paris"));
	}

	@Test
	void anUnknownDeviceGets404AndCreatesNoPlayer() throws Exception {
		result(UUID.randomUUID().toString(), Long.toString(sessionId)).andExpect(status().isNotFound());

		assertEquals(1, jdbc.sql("select count(*) from player").query(Long.class).single());
	}

	@Test
	void invalidRequestsAre400Problems() throws Exception {
		for (ResultActions bad : new ResultActions[] {
				result(null, Long.toString(sessionId)),
				result("not-a-uuid", Long.toString(sessionId)),
				result(device.toString(), "abc") }) {
			bad.andExpect(status().isBadRequest())
					.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}
	}

	private JsonNode withoutInstance(String body) {
		ObjectNode node = (ObjectNode) json.readTree(body);
		node.remove("instance");
		return node;
	}
}
