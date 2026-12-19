package com.trianglobe.game;

import com.trianglobe.geography.GeoPoint;

/**
 * Immutable snapshot of one hidden answer point, as the game aggregate sees
 * it. The content package owns the persistent puzzle/target data (a separate
 * aggregate); the application service hands PlaySession this snapshot so all
 * matching happens in memory without a cross-aggregate JPA association.
 */
public record Target(long id, String name, GeoPoint location, int rank) {
}
