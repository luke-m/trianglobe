package com.trianglobe.geography;

import java.util.Objects;

/**
 * A UN M49 area above country level: a region ("Western Africa") or a
 * continent ("Africa"), with its M49 code. Value object.
 */
public record Area(String code, String name) {

	public Area {
		Objects.requireNonNull(code, "code");
		Objects.requireNonNull(name, "name");
	}
}
