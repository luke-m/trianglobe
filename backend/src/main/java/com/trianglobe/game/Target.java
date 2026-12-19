package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;
import com.trianglobe.geography.Place;

/**
 * Immutable snapshot of one hidden answer point, as the game aggregate sees
 * it. The content package owns the persistent puzzle/target data (a separate
 * aggregate); the application service hands PlaySession this snapshot so all
 * matching happens in memory without a cross-aggregate JPA association.
 * place: its country, region and continent, for hints (spec 006).
 */
public record Target(long id, String name, GeoPoint location, int rank, Place place) {
}
