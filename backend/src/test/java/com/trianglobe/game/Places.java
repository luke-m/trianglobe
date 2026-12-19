package com.trianglobe.game;

import com.trianglobe.geography.Area;
import com.trianglobe.geography.CountryCode;
import com.trianglobe.geography.Place;

/** Places as the Atlas would report them (UN M49), for domain tests without border data. */
final class Places {

	static final Area AFRICA = new Area("002", "Africa");
	static final Area EUROPE = new Area("150", "Europe");
	static final Area AMERICAS = new Area("019", "Americas");
	static final Area WESTERN_AFRICA = new Area("011", "Western Africa");
	static final Area NORTHERN_AFRICA = new Area("015", "Northern Africa");
	static final Area WESTERN_EUROPE = new Area("155", "Western Europe");
	static final Area SOUTH_AMERICA = new Area("005", "South America");

	static final Place SENEGAL = new Place(new CountryCode("686"), WESTERN_AFRICA, AFRICA);
	static final Place COTE_DIVOIRE = new Place(new CountryCode("384"), WESTERN_AFRICA, AFRICA);
	static final Place MALI = new Place(new CountryCode("466"), WESTERN_AFRICA, AFRICA);
	static final Place EGYPT = new Place(new CountryCode("818"), NORTHERN_AFRICA, AFRICA);
	static final Place FRANCE = new Place(new CountryCode("250"), WESTERN_EUROPE, EUROPE);
	static final Place BRAZIL = new Place(new CountryCode("076"), SOUTH_AMERICA, AMERICAS);

	private Places() {
	}
}
