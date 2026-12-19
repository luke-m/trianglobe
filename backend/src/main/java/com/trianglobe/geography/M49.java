package com.trianglobe.geography;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The UN M49 geoscheme (resources/geography/m49.csv, see SOURCES.md) plus our
 * supplement for the border features M49 does not cover. Answers which region
 * and continent a country belongs to, and which countries make up an area.
 *
 * <p>Region = the intermediate region where M49 has one ("Western Africa"),
 * otherwise the sub-region ("Western Europe"); continent = the M49 region
 * (spec 006, Q2: M49 as it is, so "Americas" is one continent).
 */
public final class M49 {

	private static final String M49_RESOURCE = "/geography/m49.csv";
	private static final String SUPPLEMENT_RESOURCE = "/geography/supplement.csv";

	// column positions in the UN table
	private static final int REGION_CODE = 2;
	private static final int REGION_NAME = 3;
	private static final int SUB_REGION_CODE = 4;
	private static final int SUB_REGION_NAME = 5;
	private static final int INTERMEDIATE_CODE = 6;
	private static final int INTERMEDIATE_NAME = 7;
	private static final int COUNTRY_NAME = 8;
	private static final int COUNTRY_CODE = 9;

	private final Map<CountryCode, Place> countries = new HashMap<>();
	private final Map<CountryCode, String> countryNames = new HashMap<>();
	private final Map<String, Place> uncodedFeatures = new HashMap<>();
	private final Map<String, Area> areas = new HashMap<>();
	private final Map<String, Set<CountryCode>> members = new HashMap<>();

	private M49() {
	}

	public static M49 fromClasspath() {
		M49 table = new M49();
		for (List<String> row : readCsv(M49_RESOURCE)) {
			table.addCountry(row);
		}
		for (List<String> row : readCsv(SUPPLEMENT_RESOURCE)) {
			table.addSupplement(row);
		}
		return table;
	}

	/** The country with its region and continent; empty if M49 does not know the code. */
	public Optional<Place> placeOf(CountryCode code) {
		return Optional.ofNullable(countries.get(code));
	}

	/** Region and continent of a border feature that has no country code, by its name. */
	public Optional<Place> placeOfUncoded(String featureName) {
		return Optional.ofNullable(uncodedFeatures.get(featureName));
	}

	public Optional<String> countryName(CountryCode code) {
		return Optional.ofNullable(countryNames.get(code));
	}

	public Optional<Area> area(String code) {
		return Optional.ofNullable(areas.get(code));
	}

	/** Every country of a region or continent; empty for an unknown code. */
	public Set<CountryCode> members(String areaCode) {
		return Set.copyOf(members.getOrDefault(areaCode, Set.of()));
	}

	private void addCountry(List<String> row) {
		CountryCode code = new CountryCode(row.get(COUNTRY_CODE));
		Area continent = area(row.get(REGION_CODE), row.get(REGION_NAME));
		Area region = !row.get(INTERMEDIATE_CODE).isEmpty()
				? area(row.get(INTERMEDIATE_CODE), row.get(INTERMEDIATE_NAME))
				: area(row.get(SUB_REGION_CODE), row.get(SUB_REGION_NAME));
		countries.put(code, new Place(code, region, continent));
		countryNames.put(code, row.get(COUNTRY_NAME));
		addMember(region, code);
		addMember(continent, code);
	}

	/**
	 * Supplement rows: "name:Kosovo" for a feature without code, "code:158"
	 * for a coded country M49 does not list; both point at areas M49 knows.
	 */
	private void addSupplement(List<String> row) {
		String feature = row.get(0);
		Area region = known(row.get(1));
		Area continent = known(row.get(2));
		if (feature.startsWith("name:")) {
			uncodedFeatures.put(feature.substring("name:".length()), new Place(null, region, continent));
		} else if (feature.startsWith("code:")) {
			CountryCode code = new CountryCode(feature.substring("code:".length()));
			countries.put(code, new Place(code, region, continent));
			addMember(region, code);
			addMember(continent, code);
		} else {
			throw new IllegalStateException("supplement row must start with name: or code: — " + feature);
		}
	}

	private Area area(String code, String name) {
		if (code.isEmpty()) {
			return null;
		}
		return areas.computeIfAbsent(code, c -> new Area(c, name));
	}

	private Area known(String code) {
		Area area = areas.get(code);
		if (area == null) {
			throw new IllegalStateException("supplement refers to an area M49 does not have: " + code);
		}
		return area;
	}

	private void addMember(Area area, CountryCode code) {
		if (area != null) {
			members.computeIfAbsent(area.code(), c -> new LinkedHashSet<>()).add(code);
		}
	}

	/** Rows after the header; RFC 4180 quoting, as the UN names contain commas. */
	private static List<List<String>> readCsv(String resource) {
		InputStream in = M49.class.getResourceAsStream(resource);
		if (in == null) {
			throw new IllegalStateException("missing geography data on the classpath: " + resource);
		}
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
			List<List<String>> rows = new ArrayList<>();
			reader.readLine(); // header
			String line;
			while ((line = reader.readLine()) != null) {
				if (!line.isBlank()) {
					rows.add(splitCsvLine(line));
				}
			}
			return rows;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static List<String> splitCsvLine(String line) {
		List<String> cells = new ArrayList<>();
		StringBuilder cell = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < line.length(); i++) {
			char c = line.charAt(i);
			if (quoted) {
				if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
					cell.append('"');
					i++;
				} else if (c == '"') {
					quoted = false;
				} else {
					cell.append(c);
				}
			} else if (c == '"') {
				quoted = true;
			} else if (c == ',') {
				cells.add(cell.toString());
				cell.setLength(0);
			} else {
				cell.append(c);
			}
		}
		cells.add(cell.toString());
		return cells;
	}
}
