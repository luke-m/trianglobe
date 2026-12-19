package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 002 AC 1–4, 8, 10–12 over real HTTP and real Postgres. */
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class GuessEndpointTest extends PostgresIntegrationTest {

	private static final Instant NOON_BERLIN = Instant.parse("2026-12-16T11:00:00Z");
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

	/** Far from every fixture target: always a miss. Closest is Montreal, ~9 600 km. */
	private static final double FAR_LAT = -60.0;
	private static final double FAR_LNG = -150.0;

	/** The only fields a client may see — one whitelist per outcome. */
	static final Set<String> HIT_FIELDS = Set.of(
			"result", "seq", "targetName", "rank", "points", "guessesRemaining", "completed");
	/** Spec 006: a miss carries a hint, no distance. A cold hint is just its level. */
	static final Set<String> COLD_MISS_FIELDS = Set.of(
			"result", "seq", "hint", "level", "guessesRemaining", "completed");
	/** A hint that names an area also lists the area's countries (AC 12). */
	static final Set<String> NAMED_MISS_FIELDS = Set.of(
			"result", "seq", "hint", "level", "areaName", "countryCodes", "guessesRemaining", "completed");
	static final Set<String> PROBLEM_FIELDS = Set.of("title", "status", "detail", "instance"); // "type" is omitted while it is the default about:blank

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

	private ResultActions guess(String deviceId, String sessionPath, String body) throws Exception {
		var request = post("/api/sessions/" + sessionPath + "/guesses")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body);
		if (deviceId != null) {
			request = request.header("X-Device-Id", deviceId);
		}
		return mvc.perform(request);
	}

	private ResultActions guess(double lat, double lng) throws Exception {
		return guess(device.toString(), Long.toString(sessionId), "{\"lat\": " + lat + ", \"lng\": " + lng + "}");
	}

	private ResultActions guessTarget(int rank) throws Exception {
		TestPuzzles.FixtureTarget target = TestPuzzles.TARGETS.get(rank - 1);
		return guess(target.lat(), target.lng());
	}

	private String body(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

	private long rows(String table) {
		return jdbc.sql("select count(*) from " + table).query(Long.class).single();
	}

	// AC 1
	@Test
	void aTapOnATargetIsAHitRevealingItsNameAndRank() throws Exception {
		String body = body(guessTarget(2)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("HIT"))
				.andExpect(jsonPath("$.seq").value(1))
				.andExpect(jsonPath("$.targetName").value("Kinshasa"))
				.andExpect(jsonPath("$.rank").value(2))
				.andExpect(jsonPath("$.points").value(100))
				.andExpect(jsonPath("$.guessesRemaining").value(7))
				.andExpect(jsonPath("$.completed").value(false)));

		assertEquals(new TreeSet<>(HIT_FIELDS), allFieldNames(json.readTree(body)));
	}

	// spec 002 AC 2, spec 006 AC 4 + 11: a tap at open sea is a cold miss, no distance
	@Test
	void aTapFarOutAtSeaIsAColdMissWithoutDistance() throws Exception {
		String body = body(guess(FAR_LAT, FAR_LNG)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("MISS"))
				.andExpect(jsonPath("$.seq").value(1))
				.andExpect(jsonPath("$.hint.level").value("NONE"))
				.andExpect(jsonPath("$.guessesRemaining").value(7))
				.andExpect(jsonPath("$.completed").value(false)));

		assertEquals(new TreeSet<>(COLD_MISS_FIELDS), allFieldNames(json.readTree(body)));
	}

	// spec 006 AC 1, 12: Marseille lies in France, where Paris is still open
	@Test
	void aMissInTheCountryOfAnOpenTargetNamesTheCountry() throws Exception {
		String body = body(guess(43.2965, 5.3698)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("MISS"))
				.andExpect(jsonPath("$.hint.level").value("COUNTRY"))
				.andExpect(jsonPath("$.hint.areaName").value("France"))
				.andExpect(jsonPath("$.hint.countryCodes").value(org.hamcrest.Matchers.contains("250"))));

		assertEquals(new TreeSet<>(NAMED_MISS_FIELDS), allFieldNames(json.readTree(body)));
		assertNoTargetNamed(body);
	}

	// spec 006 AC 2: Bamako, Mali — no target in Mali, Abidjan in its region
	@Test
	void aMissInTheRegionOfAnOpenTargetNamesTheRegionAndItsCountries() throws Exception {
		String body = body(guess(12.6392, -8.0029)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.hint.level").value("REGION"))
				.andExpect(jsonPath("$.hint.areaName").value("Western Africa"))
				.andExpect(jsonPath("$.hint.countryCodes").value(
						org.hamcrest.Matchers.hasItems("466", "384", "686"))));

		assertEquals(new TreeSet<>(NAMED_MISS_FIELDS), allFieldNames(json.readTree(body)));
		assertNoTargetNamed(body);
	}

	// spec 006 AC 3: Nairobi — Eastern Africa holds no target, Africa does
	@Test
	void aMissOnTheContinentOfAnOpenTargetNamesTheContinent() throws Exception {
		guess(-1.2921, 36.8219)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.hint.level").value("CONTINENT"))
				.andExpect(jsonPath("$.hint.areaName").value("Africa"))
				.andExpect(jsonPath("$.hint.countryCodes").value(org.hamcrest.Matchers.hasItems("404", "180", "384")));
	}

	private static void assertNoTargetNamed(String body) {
		for (TestPuzzles.FixtureTarget target : TestPuzzles.TARGETS) {
			assertFalse(body.contains(target.name()), "a hint must never name a target: " + target.name());
		}
	}

	// AC 3 — the leak test: after a partial game nothing about the four
	// unfound targets appears in any guess response
	@Test
	void guessResponsesRevealNothingAboutUnfoundTargets() throws Exception {
		String hit = body(guessTarget(1));
		String miss = body(guess(FAR_LAT, FAR_LNG));
		String repeat = body(guessTarget(1));

		for (String body : new String[] { hit, miss, repeat }) {
			for (int rank = 2; rank <= 5; rank++) {
				TestPuzzles.FixtureTarget unfound = TestPuzzles.TARGETS.get(rank - 1);
				assertFalse(body.contains(unfound.name()), "leaks " + unfound.name() + ": " + body);
				assertFalse(body.contains(Double.toString(unfound.lat())), "leaks latitude of " + unfound.name());
				assertFalse(body.contains(Double.toString(unfound.lng())), "leaks longitude of " + unfound.name());
			}
		}
		assertEquals(new TreeSet<>(COLD_MISS_FIELDS), allFieldNames(json.readTree(miss)));
	}

	// AC 4
	@Test
	void tappingAnAlreadyFoundTargetAgainIsAMiss() throws Exception {
		guessTarget(1);

		guessTarget(1)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.result").value("MISS"))
				.andExpect(jsonPath("$.seq").value(2))
				.andExpect(jsonPath("$.guessesRemaining").value(6));
	}

	// AC 7 over HTTP
	@Test
	void theHitThatFindsTheLastTargetReportsFinishedWithTheLeftoverGuesses() throws Exception {
		for (int rank = 1; rank <= 4; rank++) {
			guessTarget(rank).andExpect(jsonPath("$.completed").value(false));
		}

		guessTarget(5)
				.andExpect(jsonPath("$.result").value("HIT"))
				.andExpect(jsonPath("$.seq").value(5))
				.andExpect(jsonPath("$.guessesRemaining").value(3))
				.andExpect(jsonPath("$.completed").value(true));
	}

	// AC 8
	@Test
	void aGuessOnAFinishedSessionIsA409ProblemAndStoresNothing() throws Exception {
		for (int i = 0; i < PlaySession.GUESS_BUDGET; i++) {
			guess(FAR_LAT, FAR_LNG).andExpect(status().isOk());
		}

		String body = body(guessTarget(1)
				.andExpect(status().isConflict())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)));

		assertEquals(8, rows("guess"));
		assertEquals(new TreeSet<>(PROBLEM_FIELDS), allFieldNames(json.readTree(body)));
	}

	// AC 10
	@Test
	void someoneElsesSessionAndAnUnknownSessionGetTheSame404() throws Exception {
		UUID otherDevice = UUID.randomUUID();
		startSession(otherDevice);
		String point = "{\"lat\": 48.8566, \"lng\": 2.3522}";

		String foreign = body(guess(otherDevice.toString(), Long.toString(sessionId), point)
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)));
		String unknown = body(guess(otherDevice.toString(), "999999", point)
				.andExpect(status().isNotFound()));

		assertEquals(withoutInstance(foreign), withoutInstance(unknown),
				"a foreign session must be indistinguishable from a missing one");
		assertEquals(new TreeSet<>(PROBLEM_FIELDS), allFieldNames(json.readTree(foreign)));
		assertEquals(0, rows("guess"));
	}

	/** instance echoes the request path, which differs by the id asked for. */
	private JsonNode withoutInstance(String body) {
		ObjectNode node = (ObjectNode) json.readTree(body);
		node.remove("instance");
		return node;
	}

	// AC 11
	@Test
	void anUnknownDeviceGets404AndCreatesNoPlayer() throws Exception {
		guess(UUID.randomUUID().toString(), Long.toString(sessionId), "{\"lat\": 0, \"lng\": 0}")
				.andExpect(status().isNotFound());

		assertEquals(1, rows("player"));
		assertEquals(0, rows("guess"));
	}

	// AC 12
	@Test
	void invalidRequestsAre400ProblemsAndStoreNothing() throws Exception {
		String own = device.toString();
		String id = Long.toString(sessionId);
		String valid = "{\"lat\": 0, \"lng\": 0}";

		assertBadRequest(guess(null, id, valid));
		assertBadRequest(guess("not-a-uuid", id, valid));
		assertBadRequest(guess(own, "abc", valid));
		assertBadRequest(guess(own, id, "{\"lng\": 0}"));
		assertBadRequest(guess(own, id, "{\"lat\": 0}"));
		assertBadRequest(guess(own, id, "{\"lat\": 90.5, \"lng\": 0}"));
		assertBadRequest(guess(own, id, "{\"lat\": -90.5, \"lng\": 0}"));
		assertBadRequest(guess(own, id, "{\"lat\": 0, \"lng\": 180.5}"));
		assertBadRequest(guess(own, id, "{\"lat\": 0, \"lng\": -180.5}"));
		assertBadRequest(guess(own, id, "{\"lat\": \"north\", \"lng\": 0}"));
		assertBadRequest(guess(own, id, ""));

		assertEquals(0, rows("guess"));
	}

	@Test
	void theEdgesOfTheValidRangeAreAccepted() throws Exception {
		guess(90, 180).andExpect(status().isOk());
		guess(-90, -180).andExpect(status().isOk());
	}

	private static void assertBadRequest(ResultActions result) throws Exception {
		result.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
	}

	/** Every property name in the document, at any nesting depth. */
	static Set<String> allFieldNames(JsonNode node) {
		Set<String> names = new TreeSet<>();
		if (node.isObject()) {
			for (var property : node.properties()) {
				names.add(property.getKey());
				names.addAll(allFieldNames(property.getValue()));
			}
		}
		else if (node.isArray()) {
			for (JsonNode element : node) {
				names.addAll(allFieldNames(element));
			}
		}
		return names;
	}
}
