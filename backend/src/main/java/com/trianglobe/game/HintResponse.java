package com.trianglobe.game;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.trianglobe.geography.Area;
import com.trianglobe.geography.Atlas;
import com.trianglobe.geography.CountryCode;

/**
 * A miss's hint as the client shows it (spec 006 AC 12): the level, the area's
 * name, and the countries that make it up, so the globe can colour them
 * without a geography table of its own. Cold hints carry only the level.
 *
 * <p>SERVER-AUTHORITATIVE: all of this is public geography. A target's name,
 * rank or coordinates never appear here; the endpoint tests pin the fields.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record HintResponse(HintLevel level, String areaName, List<String> countryCodes) {

	static HintResponse from(Hint hint, Atlas atlas) {
		return switch (hint.level()) {
			case NONE -> new HintResponse(HintLevel.NONE, null, null);
			case COUNTRY -> {
				CountryCode country = new CountryCode(hint.areaCode());
				yield new HintResponse(HintLevel.COUNTRY, atlas.countryName(country), List.of(country.value()));
			}
			case REGION, CONTINENT -> {
				Area area = atlas.area(hint.areaCode()).orElseThrow(
						() -> new IllegalStateException("stored hint names an unknown area: " + hint.areaCode()));
				List<String> members = atlas.members(area.code()).stream().map(CountryCode::value).sorted().toList();
				yield new HintResponse(hint.level(), area.name(), members);
			}
		};
	}
}
