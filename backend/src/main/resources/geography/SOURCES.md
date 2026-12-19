# Geography data (spec 006)

- `m49.csv` — UN Statistics Division, "Standard country or area codes for statistical use
  (M49)", English table from https://unstats.un.org/unsd/methodology/m49/overview/,
  retrieved 2026-12-19 and saved as CSV unchanged (header row kept). Used for
  country → region → continent. Region = intermediate region where M49 has one, else
  sub-region; continent = M49 region.
- `supplement.csv` — our own mapping for border features M49 does not cover: five
  features without an ISO code in Natural Earth (matched by name) and Taiwan (code 158).
  They get a region and continent here. Disputed areas: see issue #30.
- `countries-50m.json` (not in this folder in git) — copied at build time from
  `frontend/public/globe/` by the Maven resources plugin, so the server judges taps by
  the same borders the globe draws (ADR 005).
