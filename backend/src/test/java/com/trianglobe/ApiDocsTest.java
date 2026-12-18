package com.trianglobe;

import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The generated OpenAPI document (what Swagger UI renders) describes the game API
 * correctly — and, being client-facing, carries no target data either. The docs
 * are switched on here as the dev profile does; {@link ApiDocsOffByDefaultTest}
 * covers production.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = {"springdoc.api-docs.enabled=true", "springdoc.swagger-ui.enabled=true"})
class ApiDocsTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mvc;

	private JsonNode doc;

	@BeforeEach
	void loadDocument() throws Exception {
		String body = mvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		doc = new ObjectMapper().readTree(body);
	}

	@Test
	void documentsStartSessionWithItsDeviceIdHeaderAndResponses() {
		JsonNode start = doc.path("paths").path("/api/sessions").path("post");
		assertFalse(start.isMissingNode(), "POST /api/sessions is documented");

		JsonNode header = null;
		for (JsonNode p : start.path("parameters")) {
			if ("X-Device-Id".equals(p.path("name").asString())) {
				header = p;
			}
		}
		assertTrue(header != null, "X-Device-Id is documented");
		assertEquals("header", header.path("in").asString());
		assertTrue(header.path("required").asBoolean());
		assertEquals("uuid", header.path("schema").path("format").asString());

		assertEquals(Set.of("200", "201", "400", "404"), names(start.path("responses")));
	}

	@Test
	void sessionResponseSchemaHasExactlyTheClientFields() {
		JsonNode schema = doc.path("components").path("schemas").path("StartSessionResponse");
		assertEquals(Set.of("sessionId", "questionText", "guessBudget", "guessesRemaining",
				"targetCount", "bullseyeRadiusKm", "completed", "guesses"), names(schema.path("properties")));
	}

	@Test
	void documentsTheGuessAndResultEndpointsWithTheirErrorCodes() {
		JsonNode guess = doc.path("paths").path("/api/sessions/{sessionId}/guesses").path("post");
		assertEquals(Set.of("200", "400", "404", "409"), names(guess.path("responses")));

		JsonNode result = doc.path("paths").path("/api/sessions/{sessionId}/result").path("get");
		assertEquals(Set.of("200", "400", "404", "409"), names(result.path("responses")));
	}

	private static Set<String> names(JsonNode object) {
		Set<String> names = new TreeSet<>();
		object.propertyNames().forEach(names::add);
		return names;
	}
}
