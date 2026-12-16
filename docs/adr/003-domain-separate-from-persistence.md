# ADR 003: Game domain separate from persistence; sessions get a snapshot of the targets

**Status:** accepted (decided 2026-08 in M1 planning, recorded 2026-12-16 with feature 001)

**Context:** `PlaySession` enforces every game rule and needs the puzzle's targets to do it.
Targets belong to the `content` package (puzzles are authored and published there), sessions
to `game`. The obvious JPA route would make `PlaySession` an entity with an association to
`Target`, so one object would be domain model, database row and cross-package link at once.

**Decision:** The `game` domain classes carry no JPA annotations. Persistence uses separate
entity classes and a mapper that rebuilds the aggregate from stored rows on every request.
The session receives an immutable snapshot of the targets (`game.Target`), loaded by the
application service from `content` — there is no object reference from a session into the
content package.

**Why:** the rules stay testable as pure Java (44 domain tests run in well under a second,
without Spring or Postgres), the boundary between the two aggregates stays explicit, and a
change in how content is stored cannot silently change game behaviour. The rebuild from
storage is the price, and it is pinned by tests that compare a restored session with the
original.

**Rejected:**
- *Annotate the domain classes with JPA:* less code, but the domain would depend on
  Hibernate's needs (no-arg constructors, mutable fields, lazy proxies) and the rules could
  no longer be tested without a database.
- *JPA association from session to `content` target:* couples two aggregates; loading a
  session could pull or modify content data.
