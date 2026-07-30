package com.trianglobe;

import org.junit.jupiter.api.Test;

/**
 * Smoke test for the whole assembly: full Spring context + Flyway migrations
 * against a real Postgres. If wiring, schema, or entity mappings drift apart,
 * this fails before any feature test runs.
 */
class TrianglobeApplicationTests extends PostgresIntegrationTest {

	@Test
	void contextLoads() {
	}

}
