# Globe assets

- `earth-blue-marble.jpg` — NASA Blue Marble imagery (4096×2048), public domain.
  Copied from the `three-globe` npm package (MIT), `example/img/`.
- `countries-50m.json` — Natural Earth 1:50m admin-0 countries as TopoJSON, public
  domain. Copied from the `world-atlas` npm package (ISC), a dev dependency; converted
  to GeoJSON in the browser by `topojson-client` (`src/game/borders.ts`). The `.json`
  name makes Spring serve it as `application/json`, which its response compression
  covers.
