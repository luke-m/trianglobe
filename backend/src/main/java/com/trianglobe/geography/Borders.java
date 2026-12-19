package com.trianglobe.geography;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.locationtech.jts.index.strtree.STRtree;
import org.locationtech.jts.operation.distance.DistanceOp;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * The country borders the globe draws (Natural Earth 1:50m, TopoJSON), as JTS
 * polygons in a spatial index (ADR 005). Answers "which country feature is
 * this point in" and "which feature is nearest within a distance".
 *
 * <p>Coordinates are plain longitude/latitude (x/y). Some rings cross the
 * antimeridian (Russia's Chukotka, Fiji): the border data is made for
 * spherical drawing, so such a ring jumps from 179° to -180°. On a flat plane
 * that jump would cut the shape wrong, so those rings are "unwrapped" into one
 * continuous longitude range (up to 191° for Chukotka), and lookups also try
 * the point shifted by ±360°.
 */
public final class Borders {

	private static final String RESOURCE = "/geography/countries-50m.json";
	private static final String OBJECT_NAME = "countries";
	private static final double KM_PER_DEGREE_LAT = 111.0;
	/** A point is looked up as is and shifted one turn either way (unwrapped rings). */
	private static final double[] WRAP_SHIFTS = { 0.0, 360.0, -360.0 };

	/** One border feature: a country with an ISO code, or an area without one (code null). */
	public record Feature(CountryCode code, String name) {
	}

	private record Indexed(Feature feature, Geometry geometry, PreparedGeometry prepared) {
	}

	private final GeometryFactory geometries = new GeometryFactory();
	private final STRtree index = new STRtree();
	private final List<Feature> features = new ArrayList<>();
	private final Map<CountryCode, String> names = new HashMap<>();

	private Borders() {
	}

	public static Borders fromClasspath() {
		try (InputStream in = Borders.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("missing geography data on the classpath: " + RESOURCE);
			}
			Borders borders = new Borders();
			borders.load(new ObjectMapper().readTree(in));
			return borders;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Every feature of the border data, coded or not. */
	public List<Feature> features() {
		return List.copyOf(features);
	}

	public Optional<String> nameOf(CountryCode code) {
		return Optional.ofNullable(names.get(code));
	}

	/** The feature whose shape contains the point (border included); empty at sea. */
	public Optional<Feature> featureAt(GeoPoint point) {
		for (double shift : WRAP_SHIFTS) {
			Point p = toPoint(point, shift);
			Optional<Feature> found = candidates(p.getEnvelopeInternal()).stream()
					.filter(indexed -> indexed.prepared().covers(p))
					.map(Indexed::feature)
					.findFirst();
			if (found.isPresent()) {
				return found;
			}
		}
		return Optional.empty();
	}

	/**
	 * The feature nearest to the point, if its edge lies within maxDistance.
	 * Candidates come from the index (box widened by the distance), the exact
	 * distance from JTS's nearest point and the great-circle formula — in km,
	 * not degrees, so the tolerance means the same everywhere on the globe.
	 */
	public Optional<Feature> nearestWithin(GeoPoint point, Distance maxDistance) {
		double latDegrees = maxDistance.km() / KM_PER_DEGREE_LAT;
		double cosLat = Math.max(Math.cos(Math.toRadians(point.lat())), 0.01);
		double lngDegrees = Math.min(latDegrees / cosLat, 180.0);

		record Candidate(Feature feature, Distance distance) {
		}
		List<Candidate> candidates = new ArrayList<>();
		for (double shift : WRAP_SHIFTS) {
			Point p = toPoint(point, shift);
			Envelope box = new Envelope(p.getCoordinate());
			box.expandBy(lngDegrees, latDegrees);
			for (Indexed indexed : candidates(box)) {
				Coordinate nearest = DistanceOp.nearestPoints(indexed.geometry(), p)[0];
				GeoPoint onEdge = new GeoPoint(nearest.y, normalizeLng(nearest.x));
				candidates.add(new Candidate(indexed.feature(), point.distanceTo(onEdge)));
			}
		}
		return candidates.stream()
				.filter(candidate -> candidate.distance().compareTo(maxDistance) <= 0)
				.min(Comparator.comparing(Candidate::distance))
				.map(Candidate::feature);
	}

	@SuppressWarnings("unchecked")
	private List<Indexed> candidates(Envelope box) {
		return index.query(box);
	}

	private Point toPoint(GeoPoint point, double lngShift) {
		return geometries.createPoint(new Coordinate(point.lng() + lngShift, point.lat()));
	}

	private static double normalizeLng(double lng) {
		double normalized = ((lng + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
		return normalized == -180.0 && lng > 0 ? 180.0 : normalized;
	}

	/**
	 * Makes a ring that jumps across the antimeridian continuous: each point
	 * moves by whole turns so it is within 180° of the previous one. A ring
	 * that then closes was simply split by the antimeridian (Chukotka, Fiji).
	 * A ring that does not close went once around a pole (Antarctica): on the
	 * sphere it encloses the pole, so on the plane it is closed along the
	 * pole's latitude, which adds the polar cap to the shape.
	 */
	private static void unwrapAntimeridian(List<Coordinate> ring) {
		List<Coordinate> unwrapped = new ArrayList<>(ring.size());
		unwrapped.add(ring.getFirst());
		boolean jumped = false;
		for (int i = 1; i < ring.size(); i++) {
			double previous = unwrapped.getLast().x;
			double x = ring.get(i).x;
			while (x - previous > 180.0) {
				x -= 360.0;
				jumped = true;
			}
			while (x - previous < -180.0) {
				x += 360.0;
				jumped = true;
			}
			unwrapped.add(new Coordinate(x, ring.get(i).y));
		}
		if (!jumped) {
			return;
		}
		Coordinate last = unwrapped.getLast();
		if (Math.abs(last.x - ring.getLast().x) > 1e-9) {
			double meanLat = unwrapped.stream().mapToDouble(c -> c.y).average().orElse(0.0);
			double poleLat = meanLat < 0 ? -90.0 : 90.0;
			unwrapped.add(new Coordinate(last.x, poleLat));
			unwrapped.add(new Coordinate(unwrapped.getFirst().x, poleLat));
			unwrapped.add(new Coordinate(unwrapped.getFirst()));
		}
		ring.clear();
		ring.addAll(unwrapped);
	}

	// --- TopoJSON decoding -------------------------------------------------

	private void load(JsonNode topology) {
		List<List<Coordinate>> arcs = decodeArcs(topology);
		for (JsonNode object : topology.get("objects").get(OBJECT_NAME).get("geometries")) {
			JsonNode id = object.get("id");
			String name = object.get("properties").get("name").asString();
			Feature feature = new Feature(id == null || id.isNull() ? null : new CountryCode(id.asString()), name);
			Geometry geometry = switch (object.get("type").asString()) {
				case "Polygon" -> polygon(object.get("arcs"), arcs);
				case "MultiPolygon" -> {
					List<Polygon> parts = new ArrayList<>();
					for (JsonNode part : object.get("arcs")) {
						parts.add(polygon(part, arcs));
					}
					yield geometries.createMultiPolygon(parts.toArray(Polygon[]::new));
				}
				default -> null; // no area, nothing to be inside of
			};
			if (geometry == null) {
				continue;
			}
			features.add(feature);
			if (feature.code() != null) {
				names.putIfAbsent(feature.code(), name);
			}
			index.insert(geometry.getEnvelopeInternal(),
					new Indexed(feature, geometry, PreparedGeometryFactory.prepare(geometry)));
		}
		index.build();
	}

	/**
	 * Arcs are quantised and delta-encoded: each position is the offset from
	 * the previous one, in grid units that the transform scales back to degrees.
	 */
	private static List<List<Coordinate>> decodeArcs(JsonNode topology) {
		JsonNode transform = topology.get("transform");
		double scaleX = transform.get("scale").get(0).asDouble();
		double scaleY = transform.get("scale").get(1).asDouble();
		double translateX = transform.get("translate").get(0).asDouble();
		double translateY = transform.get("translate").get(1).asDouble();

		List<List<Coordinate>> arcs = new ArrayList<>();
		for (JsonNode arc : topology.get("arcs")) {
			List<Coordinate> points = new ArrayList<>();
			long x = 0;
			long y = 0;
			for (JsonNode position : arc) {
				x += position.get(0).asLong();
				y += position.get(1).asLong();
				points.add(new Coordinate(x * scaleX + translateX, y * scaleY + translateY));
			}
			arcs.add(points);
		}
		return arcs;
	}

	/** First ring is the outline, the others are holes (e.g. Lesotho in South Africa). */
	private Polygon polygon(JsonNode rings, List<List<Coordinate>> arcs) {
		LinearRing shell = null;
		List<LinearRing> holes = new ArrayList<>();
		for (JsonNode ring : rings) {
			LinearRing linearRing = ring(ring, arcs);
			if (shell == null) {
				shell = linearRing;
			} else {
				holes.add(linearRing);
			}
		}
		return geometries.createPolygon(shell, holes.toArray(LinearRing[]::new));
	}

	/**
	 * A ring is a chain of arcs. Index ~i (negative) means arc i reversed;
	 * consecutive arcs share their joint point, so it is taken only once.
	 */
	private LinearRing ring(JsonNode arcIndexes, List<List<Coordinate>> arcs) {
		List<Coordinate> coordinates = new ArrayList<>();
		for (JsonNode arcIndex : arcIndexes) {
			int i = arcIndex.asInt();
			List<Coordinate> arc = new ArrayList<>(arcs.get(i >= 0 ? i : ~i));
			if (i < 0) {
				java.util.Collections.reverse(arc);
			}
			coordinates.addAll(coordinates.isEmpty() ? arc : arc.subList(1, arc.size()));
		}
		unwrapAntimeridian(coordinates);
		if (!coordinates.getFirst().equals2D(coordinates.getLast())) {
			coordinates.add(new Coordinate(coordinates.getFirst()));
		}
		while (coordinates.size() < 4) {
			coordinates.add(new Coordinate(coordinates.getFirst()));
		}
		return geometries.createLinearRing(coordinates.toArray(Coordinate[]::new));
	}
}
