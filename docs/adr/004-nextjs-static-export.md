# ADR 004: Next.js as a static export inside the Spring Boot jar

**Status:** accepted (2026-12-18, before M2)

**Context:** The frontend is React + TypeScript + Vite + Tailwind. The `Dockerfile` bakes
the Vite build into the Spring Boot jar as static resources, so one container serves the
frontend and the API same-origin. Lukas raised Next.js on 2026-10-08 because it appears in
many job ads and is a gap on his CV. The agreed slot for the decision was after M1 and
before M2: M2 builds the globe (react-globe.gl), and switching afterwards would mean
reworking it. Today the frontend is a single health component (about 190 KB of JS), so a
switch is as cheap as it will ever be. Hosting is one t3.micro with 1 GiB RAM running Spring
(about 190–250 MB) and Postgres (about 36 MB idle) with swap ([ADR 001](001-single-ec2-over-fargate.md),
[ADR 002](002-postgres-container-on-ec2.md)). The game is server-authoritative: Spring decides
every guess, and the globe is client-side WebGL.

**Decision:** The frontend moves to Next.js (App Router) with `output: 'export'`. The build
produces static HTML/JS that the `Dockerfile` copies into the jar exactly as the Vite build
is copied today. There is no Node process at runtime. react-globe.gl is loaded as a client
component through `next/dynamic` with `ssr: false`, because it needs `window` and WebGL,
which do not exist during build-time rendering. Tailwind, Vitest + Testing Library and oxlint
stay. The migration happens as a chore before M2 feature work starts, in the fast working
mode (Claude writes the code, no learning loop).

**Why:**

- **Cheap now:** about half a day of work while the frontend is still trivial; no change to
  AWS, Terraform, memory or cost.
- **Keeps the option open:** the M2 globe, routing and the M4 admin area will exist as real
  Next.js code that Lukas can later study.
- **Defensible design:** a Node server would add memory on a 1 GiB box and do nothing that
  Spring does not already do. "Static export because the backend is authoritative" is a
  trade-off worth explaining in an interview.

**Rejected:**

- **Keep Vite + React:** zero effort and the simplest build. Rejected because it gives up
  the cheapest moment to switch. A later switch would still be possible (about one to two
  days, since a static export is mostly client components), so this was a close call.
- **Next.js as a separate Node container (SSR):** the most Next.js features (SSR, caching,
  server actions). But it needs a second image and ECR repository, a reverse proxy and
  boot-script and Terraform changes. It also adds roughly 80–150 MB of RAM (estimate, not
  measured) on an instance that already relies on swap. None of this helps the product:
  the globe is client-only, the server is authoritative, and SEO hardly matters for a
  daily puzzle. That conflicts with "boring over clever".

**Consequences and follow-ups:**

- **Limits of a static export:** no SSR, no API routes, no middleware, no `next/image`
  optimizer, and dynamic routes need `generateStaticParams` (or client-side state/query
  parameters instead). `rewrites` do not apply to the export, so the dev proxy to
  `localhost:8080` needs a dev-only configuration. Sub-pages (e.g. the M4 admin area) need
  `trailingSlash` or a small Spring forward to `index.html`.
- **CV:** Next.js goes on the CV only after a dedicated learning session (its own session
  with an explanatory output style, walking through the existing Next.js code). That
  session is deliberately postponed. Until then the fast working mode stays.
- **Docs:** `docs/SPEC.md` §4 and the `Dockerfile` comment are updated with the migration
  chore, not before.
