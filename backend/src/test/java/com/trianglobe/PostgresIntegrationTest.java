package com.trianglobe;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for integration tests that need a real database: boots the full
 * Spring context against a throwaway Postgres container (never H2 — see
 * CLAUDE.md). Subclass this instead of repeating container setup.
 */
@SpringBootTest
@Testcontainers
public abstract class PostgresIntegrationTest {

	// static + singleton pattern: ONE container serves every test subclass in
	// the JVM, started before the first test that needs it. Spring caches the
	// application context across subclasses, so the pairing stays consistent.
	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");
}
