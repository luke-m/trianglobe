package com.trianglobe.geography;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class CountryCodeTest {

	@Test
	void isThreeDigitsWithLeadingZeros() {
		assertThat(new CountryCode("004").value()).isEqualTo("004");
	}

	@Test
	void rejectsAnythingElse() {
		assertThatIllegalArgumentException().isThrownBy(() -> new CountryCode("4"));
		assertThatIllegalArgumentException().isThrownBy(() -> new CountryCode("FRA"));
		assertThatIllegalArgumentException().isThrownBy(() -> new CountryCode(null));
	}
}
