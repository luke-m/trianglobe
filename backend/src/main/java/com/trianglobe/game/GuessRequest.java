package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * A tap on the globe (spec 002 AC 12). Validated at the edge so a bad request
 * becomes a 400 problem before anything is locked or loaded; GeoPoint checks
 * the same ranges again as its own invariant.
 */
record GuessRequest(
		@NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
		@NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {

	GeoPoint toPoint() {
		return new GeoPoint(lat, lng);
	}
}
