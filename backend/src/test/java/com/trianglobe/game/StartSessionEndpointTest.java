package com.trianglobe.game;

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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spec 001 over real HTTP and real Postgres: one test per acceptance criterion. */
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class StartSessionEndpointTest extends PostgresIntegrationTest {

	/** 12:00 Berlin on the test day: far from any day boundary. */
	private static final Instant NOON_BERLIN = Instant.parse("2026-12-16T11:00:00Z");
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 16);

	/** The only fields a client may see. Anything else is a potential leak. */
	private static final Set<String> ALLOWED_FIELDS = Set.of(
			"sessionId", "questionText", "guessBudget", "guessesRemaining",
			"targetCount", "bullseyeRadiusKm", "completed", "guesses");

	/** Fields of one earlier guess in the history (spec 002 AC 16). */
	private static final Set<String> HISTORY_FIELDS = Set.of(
			"seq", "lat", "lng", "result", "targetName", "rank", "hint", "level");

	@Autowired
	private MockMvc mvc;
	@Autowired
	private MutableClock clock;

	private final ObjectMapper json = new ObjectMapper();

	@BeforeEach
	void itIsNoonInBerlin() {
		clock.set(NOON_BERLIN);
	}

	private ResultActions start(String deviceId) throws Exception {
		var request = post("/api/sessions");
		if (deviceId != null) {
			request = request.header("X-Device-Id", deviceId);
		}
		return mvc.perform(request);
	}

	private ResultActions start(UUID device) throws Exception {
		return start(device.toString());
	}

	private long rows(String table) {
		return jdbc.sql("select count(*) from " + table).query(Long.class).single();
	}

	// AC 1, 2, 4
	@Test
	void aNewPlayerStartsTodaysPuzzle() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");

		start(UUID.randomUUID())
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.sessionId").isNumber())
				.andExpect(jsonPath("$.questionText").value(TestPuzzles.QUESTION))
				.andExpect(jsonPath("$.guessBudget").value(8))
				.andExpect(jsonPath("$.guessesRemaining").value(8))
				.andExpect(jsonPath("$.targetCount").value(5))
				.andExpect(jsonPath("$.bullseyeRadiusKm").value(TestPuzzles.BULLSEYE_RADIUS_KM))
				.andExpect(jsonPath("$.completed").value(false));

		assertEquals(1, rows("player"));
		assertEquals(1, rows("play_session"));
	}

	// AC 3 — the leak test
	@Test
	void theResponseRevealsNothingAboutTheTargets() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");

		String body = start(UUID.randomUUID()).andReturn().getResponse().getContentAsString();

		// 1. only whitelisted fields, at any depth
		assertEquals(new TreeSet<>(ALLOWED_FIELDS), allFieldNames(json.readTree(body)),
				"response must contain exactly the allowed fields — a new field needs a spec change");
		// 2. no target value anywhere in the raw text
		for (TestPuzzles.FixtureTarget target : TestPuzzles.TARGETS) {
			assertFalse(body.contains(target.name()), "leaks target name " + target.name());
			assertFalse(body.contains(Double.toString(target.lat())), "leaks latitude of " + target.name());
			assertFalse(body.contains(Double.toString(target.lng())), "leaks longitude of " + target.name());
		}
	}

	// AC 5
	@Test
	void theSamePlayerGetsTheSameSessionBackLater() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");
		UUID device = UUID.randomUUID();
		String first = start(device).andReturn().getResponse().getContentAsString();
		long sessionId = json.readTree(first).get("sessionId").asLong();

		start(device)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sessionId").value(sessionId))
				.andExpect(jsonPath("$.guessesRemaining").value(8));

		assertEquals(1, rows("play_session"));
	}

	// AC 7
	@Test
	void theDayTurnsOverAtMidnightBerlinNotUtc() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED", "question of the 16th");
		TestPuzzles.insert(jdbc, TODAY.plusDays(1), "PUBLISHED", "question of the 17th");

		clock.set(Instant.parse("2026-12-16T22:59:00Z")); // 23:59 in Berlin
		start(UUID.randomUUID()).andExpect(jsonPath("$.questionText").value("question of the 16th"));

		clock.set(Instant.parse("2026-12-16T23:00:00Z")); // 00:00 in Berlin, still the 16th in UTC
		start(UUID.randomUUID()).andExpect(jsonPath("$.questionText").value("question of the 17th"));
	}

	// AC 8
	@Test
	void noPuzzleTodayIsA404ProblemAndWritesNothing() throws Exception {
		TestPuzzles.insert(jdbc, TODAY.minusDays(1), "PUBLISHED");

		start(UUID.randomUUID())
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status").value(404));

		assertEquals(0, rows("player"));
		assertEquals(0, rows("play_session"));
	}

	// AC 9
	@Test
	void aMissingDeviceIdIsA400Problem() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");

		start((String) null)
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

		assertEquals(0, rows("player"));
	}

	// AC 9
	@Test
	void aDeviceIdThatIsNotAUuidIsA400Problem() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");

		for (String invalid : new String[] { "", "   ", "not-a-uuid", "x".repeat(65) }) {
			start(invalid)
					.andExpect(status().isBadRequest())
					.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
		}

		assertEquals(0, rows("player"));
	}

	// AC 10
	@Test
	void draftAndScheduledPuzzlesAreInvisible() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "DRAFT");
		start(UUID.randomUUID()).andExpect(status().isNotFound());

		jdbc.sql("update puzzle set status = 'SCHEDULED'").update();
		start(UUID.randomUUID()).andExpect(status().isNotFound());

		assertEquals(0, rows("player"));
	}

	// AC 11
	@Test
	void aFinishedSessionComesBackMarkedCompleted() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");
		UUID device = UUID.randomUUID();
		long sessionId = json.readTree(start(device).andReturn().getResponse().getContentAsString())
				.get("sessionId").asLong();
		for (int seq = 1; seq <= PlaySession.GUESS_BUDGET; seq++) {
			jdbc.sql("insert into guess (session_id, seq, lat, lng, distance_km, hint_level) values (?, ?, -60, -150, 9000, 'NONE')")
					.params(sessionId, seq).update();
		}

		String body = start(device)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sessionId").value(sessionId))
				.andExpect(jsonPath("$.completed").value(true))
				.andExpect(jsonPath("$.guessesRemaining").value(0))
				.andReturn().getResponse().getContentAsString();

		Set<String> allowed = new TreeSet<>(ALLOWED_FIELDS);
		allowed.addAll(HISTORY_FIELDS);
		Set<String> actual = allFieldNames(json.readTree(body));
		assertTrue(allowed.containsAll(actual), "unexpected fields: " + actual);
	}

	// AC 11 as amended by spec 002 Q1: leftover guesses are reported
	@Test
	void aSessionFinishedEarlyReportsItsLeftoverGuesses() throws Exception {
		long puzzleId = TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");
		UUID device = UUID.randomUUID();
		long sessionId = json.readTree(start(device).andReturn().getResponse().getContentAsString())
				.get("sessionId").asLong();
		var targetIds = jdbc.sql("select id from target where puzzle_id = ? order by rank")
				.param(puzzleId).query(Long.class).list();
		for (int i = 0; i < targetIds.size(); i++) {
			var target = TestPuzzles.TARGETS.get(i);
			jdbc.sql("insert into guess (session_id, seq, lat, lng, matched_target_id) values (?, ?, ?, ?, ?)")
					.params(sessionId, i + 1, target.lat(), target.lng(), targetIds.get(i)).update();
		}

		start(device)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.completed").value(true))
				.andExpect(jsonPath("$.guessesRemaining").value(3));
	}

	// --- spec 002 AC 16: earlier guesses come back for a redraw ------------

	private void guess(UUID device, long sessionId, double lat, double lng) throws Exception {
		mvc.perform(post("/api/sessions/" + sessionId + "/guesses")
						.header("X-Device-Id", device.toString())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"lat\": " + lat + ", \"lng\": " + lng + "}"))
				.andExpect(status().isOk());
	}

	@Test
	void aFreshSessionHasAnEmptyHistory() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");

		start(UUID.randomUUID()).andExpect(jsonPath("$.guesses").isEmpty());
	}

	@Test
	void resumingReturnsEveryEarlierGuessInOrderWithItsOutcome() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");
		UUID device = UUID.randomUUID();
		long sessionId = json.readTree(start(device).andReturn().getResponse().getContentAsString())
				.get("sessionId").asLong();
		TestPuzzles.FixtureTarget kinshasa = TestPuzzles.TARGETS.get(1);
		guess(device, sessionId, -60, -150);
		guess(device, sessionId, kinshasa.lat(), kinshasa.lng());
		guess(device, sessionId, -60, -150);

		String body = start(device)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.guessesRemaining").value(5))
				.andExpect(jsonPath("$.guesses.length()").value(3))
				.andExpect(jsonPath("$.guesses[0].seq").value(1))
				.andExpect(jsonPath("$.guesses[0].lat").value(-60.0))
				.andExpect(jsonPath("$.guesses[0].lng").value(-150.0))
				.andExpect(jsonPath("$.guesses[0].result").value("MISS"))
				.andExpect(jsonPath("$.guesses[0].hint.level").value("NONE"))
				.andExpect(jsonPath("$.guesses[0].distanceKm").doesNotExist())
				.andExpect(jsonPath("$.guesses[0].targetName").doesNotExist())
				.andExpect(jsonPath("$.guesses[1].seq").value(2))
				.andExpect(jsonPath("$.guesses[1].result").value("HIT"))
				.andExpect(jsonPath("$.guesses[1].targetName").value("Kinshasa"))
				.andExpect(jsonPath("$.guesses[1].rank").value(2))
				.andExpect(jsonPath("$.guesses[1].hint").doesNotExist())
				.andExpect(jsonPath("$.guesses[2].seq").value(3))
				.andReturn().getResponse().getContentAsString();

		Set<String> allowed = new TreeSet<>(ALLOWED_FIELDS);
		allowed.addAll(HISTORY_FIELDS);
		assertEquals(allowed, allFieldNames(json.readTree(body)),
				"a new field in the history needs a spec change");
	}

	// spec 002 AC 16 + AC 3: the history names found targets only
	@Test
	void theHistoryRevealsNothingAboutUnfoundTargets() throws Exception {
		TestPuzzles.insert(jdbc, TODAY, "PUBLISHED");
		UUID device = UUID.randomUUID();
		long sessionId = json.readTree(start(device).andReturn().getResponse().getContentAsString())
				.get("sessionId").asLong();
		TestPuzzles.FixtureTarget paris = TestPuzzles.TARGETS.getFirst();
		guess(device, sessionId, paris.lat(), paris.lng());
		guess(device, sessionId, -60, -150);

		String body = start(device).andReturn().getResponse().getContentAsString();

		for (TestPuzzles.FixtureTarget unfound : TestPuzzles.TARGETS.subList(1, 5)) {
			assertFalse(body.contains(unfound.name()), "leaks " + unfound.name());
			assertFalse(body.contains(Double.toString(unfound.lat())), "leaks latitude of " + unfound.name());
			assertFalse(body.contains(Double.toString(unfound.lng())), "leaks longitude of " + unfound.name());
		}
	}

	/** Every property name in the document, at any nesting depth. */
	private static Set<String> allFieldNames(JsonNode node) {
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
