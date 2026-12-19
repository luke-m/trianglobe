# 005 — End reveal and score breakdown: Tasks

**Status:** implemented 2026-12-19 (T7–T9 added by the amendment) · **Spec:** [spec.md](spec.md) · **Plan:** [plan.md](plan.md)

Each task starts with its failing tests, ends green, and is committed on its own
(conventional commit). ⚠ marks the tasks containing a "needs human review" area.
Open issues checked 2026-12-19: none is covered by 005. #14 (share text, M5), #15
(HTTPS) and #13 (mobile gestures, right after 005) were split off from it; #10 and #11
stay parked.

| # | Task | Tests first (in plain words) | ACs |
|---|---|---|---|
| T1 | **Move the play drawing into `playScene`** (`globeScene.ts`, `Globe.tsx` uses it) | For hits, misses and a pending tap: the same rings (bullseye, distance, pending) and labels as today, with the same colours. Pure refactor, no visible change. | 004: 6, 7, 7a, 7b |
| T2 ⚠ | **`revealScene`** | From a fixed result: one label "Name — place N of M" and one bullseye ring per target, green if found, red if not; one unlabelled marker per tap; no distance rings; nothing that is not in the result. | 1, 2, 3, 4 |
| T3 | **`RevealPanel`** (list + score) and wiring into `GamePanel` | Targets in rank order; "found with guess N" or "not found"; score lines exactly as sent, singular/plural ("1 unused guess"); total. | 6, 7 |
| T4 ⚠ | **Reveal on the globe** (`reveal` prop, `Game.tsx`, `Globe.tsx` draws `revealScene`) | Page flow with the globe stub: no reveal and no unconfirmed target name during play; after the round the stub and panel get the reveal; result fetch fails → retry → reveal; already finished session on load → reveal. | 1, 4, 5, 8 |
| T5 | **Hand check** on desktop in the production build (`prod-build`, :8081): a won and a lost round, colours, labels, taps next to targets; CPU idle after the loop pauses; rotation smooth with the reveal drawn | — | 1–3, 9 |
| T7 | **Result dialog** (`ResultDialog.tsx`, open state in `Game.tsx`, "Show result" button) | Opens by itself when the result arrives; close button and Escape close it; "Show result" reopens it; a finished round on load opens it; nothing of it during play. | 5a, 6, 7, 8 |
| T8 | **Full-screen layout** (`page.tsx`, `Game.tsx`, `Globe.tsx` sizing) | jsdom has no layout engine: checked by hand (no page scrollbar during play and in the reveal, wheel over the globe zooms only). | 8a |
| T9 | **Hand check again** on desktop: dialog open/close/reopen, no scrollbar at several window sizes, idle render loop and frame rate unchanged | — | 5a, 8a, 9 |
| T6 | **Gates and wrap-up:** frontend typecheck + lint + tests + build, `./mvnw verify`, push after your go, CI green; issues reconciled; agentic log; final report; next session (#13) proposed | — | all |

## Order and stopping points

T1 → T6 in order. Implementation runs through without stopping per task; it stops early
only if something contradicts the spec or plan.

**⚠ review areas:** T2 and T4 — the server-authoritative rule on the client side
(AC 4): target data is drawn only from the result of a finished session.
