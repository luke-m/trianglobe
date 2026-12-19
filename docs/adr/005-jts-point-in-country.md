# ADR 005: JTS for "which country is this point in"

**Status:** accepted (2026-12-19, spec 006, Q9)

**Context:** Spec 006 replaces the miss distance with region hints: the server must decide
which country a tap lies in, and which country lies nearest when a tap is just off a coast
(25 km tolerance). It must be the server, not the client (server-authoritative, constitution
I). The country borders are Natural Earth 1:50m (241 features, some with holes such as
South Africa around Lesotho, many made of several parts, Russia and Fiji split at the
antimeridian), the same file the globe draws. PostGIS is excluded on purpose (constitution
VI): five targets a day and one lookup per tap do not justify a spatial database. The box is
a t3.micro with 1 GiB ([ADR 001](001-single-ec2-over-fargate.md)).

**Decision:** The backend uses **JTS** (`org.locationtech.jts:jts-core`), the standard Java
geometry library, inside a new domain package `geography`. At startup it decodes the
globe's TopoJSON into JTS polygons, indexes them in an `STRtree`, and keeps them in memory.
A lookup is a bounding-box query plus a point-in-polygon test (`contains`); the coast
tolerance uses JTS's nearest point on a polygon and the game's existing Haversine for the
distance in km. The game aggregate never sees JTS: it receives a `Place` (country, region,
continent).

**Why:**

- **Correct on the hard cases for free:** holes, multi-part countries and nearest-point
  distance are what JTS exists for; a hand-written version would re-solve them and need
  its own tests for each.
- **Boring:** JTS is the geometry engine underneath GeoTools, Hibernate Spatial and
  GeoServer, maintained by the Eclipse LocationTech project, about 1 MB, no transitive
  dependencies.
- **Fits the infrastructure:** in memory, no new service; 241 polygons at 1:50m are a few
  MB of heap.
- **Interview line:** "Spatial lookup without a spatial database — an in-memory index,
  because the data is small and read-only."

**Rejected:**

- **PostGIS:** the "real" answer for spatial queries, but a new database extension and
  migration path for a read-only lookup over 241 shapes. Excluded by the constitution.
- **Hand-written ray casting:** about 50 lines for point-in-polygon, but holes,
  multi-polygons and the nearest-coast distance would each need their own code and tests.
  Reinventing it is not where this project's quality should show.
- **GeoTools:** reads shapefiles and GeoJSON directly, but pulls in a large dependency tree
  for one lookup.
- **Client decides the country:** no server work at all, but then the client controls the
  game rule — a lying client could probe hints for free. Violates constitution I.

**Consequences:** TopoJSON has no maintained Java reader, so the backend has its own small
decoder (tested against known points). The border file has one source,
`frontend/public/globe/`, which the backend build copies onto its classpath. The same file
holds the game's view of disputed borders (#30).
