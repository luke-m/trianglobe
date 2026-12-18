# Globe assets

Copied from the `three-globe` npm package (MIT), `example/` folder:

- `earth-blue-marble.jpg` — NASA Blue Marble imagery, public domain.
- `countries.json` — Natural Earth 1:110m admin-0 countries, public domain.

`countries.json` holds GeoJSON; the `.json` name makes Spring serve it as
`application/json`, which its response compression covers.
