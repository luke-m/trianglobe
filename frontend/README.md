# Trianglobe frontend

Next.js (App Router) built as a **static export** (`output: 'export'`, see
[ADR-004](../docs/adr/004-nextjs-static-export.md)): `npm run build` writes plain HTML/JS
to `out/`, which the `Dockerfile` bakes into the Spring Boot jar. No Node server runs in
production.

- `npm run dev` — dev server on :3000; `/api/*` is proxied to Spring on :8080
  (dev-only rewrite, the export ignores rewrites).
- `npm run typecheck`, `npm run lint` (oxlint), `npm test` (Vitest + Testing Library).
- Browser-only libraries (e.g. the M2 globe, which needs `window` and WebGL) go in a
  `'use client'` component and are loaded with `next/dynamic` and `ssr: false`.
