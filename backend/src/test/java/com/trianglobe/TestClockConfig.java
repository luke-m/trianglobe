package com.trianglobe;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Replaces the application clock with a settable one. Shared by every test
 * class that needs it, so they also share one cached Spring context.
 */
@TestConfiguration
public class TestClockConfig {

	@Bean
	@Primary
	MutableClock testClock() {
		return new MutableClock();
	}
}
