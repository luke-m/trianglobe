# 006 — Region hints instead of miss distance

**Status:** implemented 2026-12-19
· **Milestone:** M2 · **Owner:** Lukas ·
**Issues:** #11 (replaces its distance-based options), #20 (partial points move in here;
tuning the numbers stays in #20 after a playtest), #30 (disputed borders), #32 (hint fading idea)

## What

A miss no longer tells the player *how far* the closest unfound city is. It tells them
*which part of the world is right*: the right country, the right region (e.g. "Western
Africa"), the right continent, or nothing. The globe colours the named area from warm to
hot. A target the player never found, but whose country they tapped, still earns partial
points.

## Why

With a globe in front of them, players treat a distance like a ruler: one ring through a
suspected city confirms it, three rings meet in one point (Lukas's playtest 2026-12-18,
#11). Games that work with distance and direction (e.g. Worldle) get away with it because
they show no map. Placing things on the globe is the core of this game, so the feedback
has to change instead: it should reward geography knowledge, not geometry.

Cheating by a dedicated player (e.g. with a map in another tab) cannot be prevented and is
not a goal. The server-authoritative rule stays as it is: no target data before it is
found or the round ends.

## The rule (proposed amendment to SPEC §2)

> **Miss:** guess consumed; feedback = the most specific area the tap shares with **any
> unfound** target: its **country**, else its **region**, else its **continent**, else
> none ("cold"). The hint names the area but not the target. No distance, no direction.
>
> **Scoring:** found target = 100 pts; unfound target whose country the player tapped =
> partial points (Q11–Q13); unused guess = +25 pts. Max 575.

Example — targets include Dakar (Senegal) and Abidjan (Côte d'Ivoire), both unfound:

| Tap | Hint | Why |
|---|---|---|
| in Senegal, 120 km from Dakar | "Senegal" | country of an unfound target |
| in Mali | "Western Africa" | no target in Mali, but two in its region |
| in Egypt | "Africa" | same continent, other region |
| in Brazil | cold | nothing in common with any unfound target |
| in Senegal, after Dakar is found | "Western Africa" | only unfound targets count; Abidjan is still open |

A hint at region level can leave the player stuck if they cannot work out the country. That
is intended: it is where geography knowledge pays off, and every probing tap costs a guess.

**Areas:** country = the country the tap lies in, by the same border data the globe shows
(Natural Earth 1:50m). Region and continent come from the **UN M49 geoscheme** as it is
(Q2): continent = M49 region (Africa, Americas, Asia, Europe, Oceania), region = its most
specific subdivision (intermediate region where M49 has one, e.g. "Western Africa", "South
America"; otherwise the sub-region, e.g. "Western Europe"). Both are keyed by the ISO 3166-1
numeric code the border data already uses.

## Acceptance criteria (draft)

### Hint (server)

1. **Country hint:** a miss inside a country that holds at least one unfound target answers
   with level COUNTRY and that country's name.
2. **Region hint:** otherwise, a miss in a country whose M49 region holds an unfound target
   answers REGION and the region's name.
3. **Continent hint:** otherwise, CONTINENT and the continent's name.
4. **Cold:** otherwise, a hint of level NONE.
5. **Unfound only:** found targets never produce a hint (the Dakar row above).
6. **Hit unchanged:** a tap within the bullseye of an unfound target is a hit exactly as
   today, whatever country it lies in (a bullseye can cross a border).
7. **Coast tolerance (Q4):** a tap at sea within a named tolerance (`COAST_TOLERANCE_KM`,
   proposal 25 km) of land counts as the nearest country; if two countries are in reach
   (e.g. the Strait of Gibraltar), the nearer one wins. Further out, the tap lies in no
   country and its hint is NONE.
8. **Rule in the aggregate:** `PlaySession` decides the hint; finding the country of a
   point is a domain service with no framework dependency. Geometry via JTS (Q9, ADR-005),
   no PostGIS (constitution VI).
9. **Hint stored (Q8):** each miss stores its hint with the guess, so a reloaded round
   shows every past miss with the hint it got when it was made, even if border data
   changes later.
10. **Server-authoritative:** the hint reveals an area, never a target's name, rank or
    coordinates, and the server alone decides the tap's country (the client never sends
    one).

### Client contract

11. **No distance (Q7):** no response to the client carries a miss distance any more —
    not the guess response, not the running session's history, not the result. The server
    keeps storing it (the guess table requires it for a miss).
12. **Hint payload:** a miss response carries the hint level, the area's name, and the
    ISO numeric codes of the countries that make up the area, so the frontend can colour
    it without a geography table of its own. All of this is public geography, not target
    data.

### Frontend

13. **Hint named (Q5):** each miss shows its hint in the guess list with the area's name
    ("Western Africa is right", "Cold").
14. **Hint coloured (Q6, amended 2026-12-19 after Lukas's playtest):** the area of every
    miss hint is marked on the globe on a cold → hot scale in light, warm colours:
    continent yellow, region light orange, country orange — never red or a dark red-orange,
    which reads as "wrong". Continent and region are **hatched** (stripes in their colour),
    so they stay visible on desert and other light ground; the country is a solid fill.
    Each hinted area has its own stripe direction, and within an area the stripes look
    straight and parallel, not fanning out from a visible point, and keep the same width
    from the middle to the edge. Stripes are fine: zoomed in, about 60 km apart (at least
    five across Iceland); zoomed out, never finer than a few screen pixels. Markings are
    translucent enough that the satellite image stays readable through them. No marking may flicker or
    break into fragments while the globe moves, and returning to the tab with unchanged
    hints redraws nothing. A cold miss shows its tap in a cold colour and marks
    nothing. Where hints overlap, each country shows the hottest hint it ever got. Hints
    stay as they were said, also after the target behind them is found (Q14).
14b. **Hint labels translucent (amended 2026-12-19):** the hint names on the globe are
    drawn slightly translucent, so they cover less of the relief underneath. (A
    see-through-on-hover variant was built and withdrawn the same day: touch devices have
    no hover. Keeping the relief readable under hints is open, see issue "hints hide relief".)
14a. **Names on the globe (amended 2026-12-19):** labels on the globe show names without
    accents ("Cote d'Ivoire"), because the globe's label font has no accented Latin
    letters; text outside the globe keeps them ("Côte d'Ivoire is right.").
15. **Distance ring gone:** no circle with the miss distance (replaces 004 AC 7b). The
    bullseye ring around every tap stays (004 AC 7a).
16. **Only server data:** the frontend shows the hint the server sent and derives no area
    itself.
17. **End reveal:** the hint colours are hidden in the reveal like the tap rings (005 AC 3).

### Scoring

18. **Partial points (proposal, Q11–Q13):** at the end of a round, every **unfound**
    target in whose country the player made at least one miss scores
    `COUNTRY_PARTIAL_POINTS` (proposal 25). Found targets score 100 as today; one tap can
    give partial points to several targets in the same country.
19. **Breakdown shows it:** the result's score breakdown and the reveal list show partial
    points per target ("Paris — not found, right country +25").
20. **Max unchanged:** the maximum stays 575 (all five found, three guesses left).

### Content

21. **Targets know their country:** every target stores its ISO numeric country code; the
    sample puzzle is updated. Region and continent are never stored, they follow from the
    country.
22. **Authoring rule (Q1/Q3):** puzzles whose targets all lie in one country are
    discouraged until a level below country exists; this is written down for authors
    (SPEC §2 content note, later the admin area in M4).

## Out of scope

- **Disputed borders** (e.g. Western Sahara drawn as part of Morocco): the game inherits the
  border data's view. Decided before the public launch — issue #30 (M5).
- A level below country (states, provinces) for single-country puzzles — later, after the
  MVP (Q1).
- Tuning the score numbers — after a playtest with this mechanic (#20).
- Fading older hints or showing only the latest hint — idea, issue #32 (Q14).
- Visual polish (#10), design round (#16), globe vs. flat map (#18).

## Clarifications (2026-12-19, decided by Lukas)

- **Q1 Levels:** country → region → continent → cold for the MVP. A finer level for
  single-country questions is a later addition.
- **Q2 Continent:** UN M49 as it is, for simplicity. Revisit if playtests show it
  confuses ("Americas").
- **Q3 Single-country puzzles:** discouraged for authors for now (AC 22).
- **Q4 Sea taps:** coast tolerance as proposed; the nearer country wins where several are
  in reach. Rare case, players mostly won't tap there.
- **Q5 Wording:** always name the area — M49 regions (e.g. "Western Asia") are not obvious
  from the map, and naming them is part of the fun.
- **Q6 Globe:** highlight the area, on a cold → hot scale by hint level.
- **Q7 Distance:** removed from the client entirely. Lukas raised scoring here: a target
  not found but nearly found (right country) should earn partial points → AC 18–20.
- **Q8 Storage:** store the hints.
- **Q9 Geometry:** JTS, no own implementation. Recorded as ADR-005 with the plan.
- **Q10 Existing data:** no backfill; production data is wiped on deploy anyway (#4).
- **Q11 Partial-point levels:** country only.
- **Q12 Amount:** 25, a named constant, tuned in #20.
- **Q13 When earned:** no order is imposed; the score is computed once at the end from the
  stored taps. Accepted side effect: a player can spend guesses probing every continent
  and colour the whole map lukewarm — odd, but it costs guesses and is allowed.
- **Q14 Stale hint colours:** variant A — hints stay as they were said (AC 14). Fading only
  the hints whose target was found is rejected: it would leak, for free, which regions
  still hold a target. Fading all older hints alike after a hit (C), or showing only the
  latest hint, is parked as issue #32 for after a playtest.
