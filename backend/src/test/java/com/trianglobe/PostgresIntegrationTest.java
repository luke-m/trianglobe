package com.trianglobe;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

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
	// Docker's official image, pulled from AWS's public mirror instead of
	// Docker Hub: GitHub's runners share IPs and hit Docker Hub's anonymous
	// pull limit (429). Same image, same tag — Testcontainers only needs to
	// be told it is a Postgres image.
	private static final DockerImageName POSTGRES_IMAGE =
			DockerImageName.parse("public.ecr.aws/docker/library/postgres:16-alpine").asCompatibleSubstituteFor("postgres");

	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(POSTGRES_IMAGE);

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
