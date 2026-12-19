package com.trianglobe.game;

import java.util.Objects;

/**
 * The feedback a miss gets (spec 006): the most specific area the tap shares
 * with an unfound target, by its code — a country code for COUNTRY, an M49
 * area code for REGION and CONTINENT, nothing for NONE ("cold").
 *
 * <p>SERVER-AUTHORITATIVE: it names an area, never a target. Value object.
 */
public record Hint(HintLevel level, String areaCode) {

	public static final Hint COLD = new Hint(HintLevel.NONE, null);

	public Hint {
		Objects.requireNonNull(level, "level");
		if ((areaCode == null) != (level == HintLevel.NONE)) {
			throw new IllegalArgumentException("a hint names an area exactly when it is not cold: " + level + "/" + areaCode);
		}
	}
}
