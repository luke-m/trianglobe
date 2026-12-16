package com.trianglobe;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for integration tests that need a real database: boots the full
 * Spring context against a throwaway Postgres container (never H2 — see
 * CLAUDE.md). Subclass this instead of repeating container setup.
 */
@SpringBootTest
public abstract class PostgresIntegrationTest {

	// Singleton container: started once per JVM in the static block and never
	// stopped by JUnit (Testcontainers' Ryuk removes it when the JVM exits).
	// Deliberately NOT @Testcontainers/@Container: that pair stops the container
	// after each test class, while Spring keeps the cached context pointing at
	// the dead port — the second integration test class then fails to connect.
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

	static {
		POSTGRES.start();
	}

	@Autowired
	protected JdbcClient jdbc;

	/** Every test starts from empty tables: the container is shared, the data is not. */
	@BeforeEach
	void emptyAllTables() {
		jdbc.sql("truncate guess, play_session, player, target, puzzle restart identity cascade").update();
	}
}
