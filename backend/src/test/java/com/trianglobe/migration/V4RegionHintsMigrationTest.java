package com.trianglobe.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.trianglobe.PostgresIntegrationTest;

/**
 * Spec 006 AC 9, 21: V4 migrates a database that already holds V3 data —
 * the sample puzzle and old distance-only misses — and its constraints hold
 * afterwards. Runs in its own schema, so the application's tables stay as
 * they are.
 */
class V4RegionHintsMigrationTest extends PostgresIntegrationTest {

	@Autowired
	private DataSource dataSource;

	private String schema;
	private JdbcClient db;

	@BeforeEach
	void migrateASeparateSchemaToV3() {
		schema = "v4_" + UUID.randomUUID().toString().replace("-", "");
		flyway("3").migrate();
		db = JdbcClient.create(dataSource);
	}

	private Flyway flyway(String target) {
		return Flyway.configure().dataSource(dataSource).schemas(schema).target(target).load();
	}

	private String t(String table) {
		return schema + "." + table;
	}

	private long insertPuzzleWithTarget(String targetName) {
		long puzzleId = db.sql("insert into " + t("puzzle")
				+ " (date, question_text, source_note, as_of_date, bullseye_radius_km, status)"
				+ " values (current_date, 'q', 's', current_date, 50, 'PUBLISHED') returning id")
				.query(Long.class).single();
		db.sql("insert into " + t("target") + " (puzzle_id, name, lat, lng, rank) values (?, ?, 1, 1, 1)")
				.params(puzzleId, targetName).update();
		return puzzleId;
	}

	@Test
	void backFillsTheSampleCitiesAndMarksOldMissesCold() {
		long puzzleId = insertPuzzleWithTarget("Paris");
		long targetId = db.sql("select id from " + t("target")).query(Long.class).single();
		long playerId = db.sql("insert into " + t("player") + " (device_id) values (gen_random_uuid()::text) returning id")
				.query(Long.class).single();
		long sessionId = db.sql("insert into " + t("play_session") + " (player_id, puzzle_id) values (?, ?) returning id")
				.params(playerId, puzzleId).query(Long.class).single();
		db.sql("insert into " + t("guess") + " (session_id, seq, lat, lng, distance_km) values (?, 1, 0, 0, 1234.5)")
				.param(sessionId).update();
		db.sql("insert into " + t("guess") + " (session_id, seq, lat, lng, matched_target_id) values (?, 2, 1, 1, ?)")
				.params(sessionId, targetId).update();

		flyway("4").migrate();

		assertThat(db.sql("select country_code from " + t("target")).query(String.class).single()).isEqualTo("250");
		assertThat(db.sql("select hint_level from " + t("guess") + " where seq = 1").query(String.class).single())
				.isEqualTo("NONE");
		assertThat(db.sql("select hint_level from " + t("guess") + " where seq = 2").query(String.class).optional())
				.isEmpty();
	}

	@Test
	void failsLoudlyOnATargetItCannotPlace() {
		insertPuzzleWithTarget("Atlantis");

		assertThatThrownBy(() -> flyway("4").migrate()).hasMessageContaining("country_code");
	}

	@Test
	void constraintsRejectAHitWithAHintAndAMissWithout() {
		long puzzleId = insertPuzzleWithTarget("Dakar");
		flyway("4").migrate();
		long targetId = db.sql("select id from " + t("target")).query(Long.class).single();
		long playerId = db.sql("insert into " + t("player") + " (device_id) values (gen_random_uuid()::text) returning id")
				.query(Long.class).single();
		long sessionId = db.sql("insert into " + t("play_session") + " (player_id, puzzle_id) values (?, ?) returning id")
				.params(playerId, puzzleId).query(Long.class).single();
		String insert = "insert into " + t("guess")
				+ " (session_id, seq, lat, lng, matched_target_id, distance_km, hint_level, hint_area_code)"
				+ " values (?, ?, 0, 0, ?, ?, ?, ?)";

		assertThatThrownBy(() -> db.sql(insert).params(sessionId, 1, targetId, null, "COUNTRY", "686").update())
				.as("hit with a hint").hasMessageContaining("guess_hint_iff_miss");
		assertThatThrownBy(() -> db.sql(insert).params(sessionId, 1, null, 10.0, null, null).update())
				.as("miss without a hint").hasMessageContaining("guess_hint_iff_miss");
		assertThatThrownBy(() -> db.sql(insert).params(sessionId, 1, null, 10.0, "REGION", null).update())
				.as("region hint without an area").hasMessageContaining("guess_hint_area_iff_named");
		assertThatThrownBy(() -> db.sql(insert).params(sessionId, 1, null, 10.0, "NONE", "011").update())
				.as("cold hint with an area").hasMessageContaining("guess_hint_area_iff_named");

		db.sql(insert).params(sessionId, 1, null, 10.0, "REGION", "011").update();
		db.sql(insert).params(sessionId, 2, targetId, null, null, null).update();
	}
}
