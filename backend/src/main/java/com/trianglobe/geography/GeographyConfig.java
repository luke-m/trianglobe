package com.trianglobe.geography;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One Atlas for the whole application, built at startup. A missing or broken
 * data file fails the start instead of the first guess (spec 006 plan).
 */
@Configuration(proxyBeanMethods = false)
class GeographyConfig {

	@Bean
	Atlas atlas() {
		Atlas atlas = Atlas.fromClasspath();
		if (!atlas.countriesWithoutPlace().isEmpty()) {
			throw new IllegalStateException("border features without a place in M49 or the supplement: "
					+ atlas.countriesWithoutPlace());
		}
		return atlas;
	}
}
