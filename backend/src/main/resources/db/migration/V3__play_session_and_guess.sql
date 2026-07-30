-- One player's attempt at one day's puzzle, and every tap they made (SPEC §6).

create table play_session (
    id           bigint      generated always as identity primary key,
    -- no cascade: a played session blocks deletion of its player/puzzle —
    -- history must not vanish silently because content was cleaned up
    player_id    bigint      not null references player (id),
    puzzle_id    bigint      not null references puzzle (id),
    started_at   timestamptz not null default now(),
    -- null = still in progress; set exactly once when the session ends
    completed_at timestamptz,
    guesses_used int         not null default 0,
    score        int,

    -- THE one-attempt-per-day rule. Application code checks it too, but only
    -- this line makes a race (double-tap, two tabs) physically unable to
    -- create two attempts.
    constraint session_one_attempt_per_puzzle unique (player_id, puzzle_id),
    constraint session_guesses_used_not_negative check (guesses_used >= 0),
    -- a score exists exactly when the session is finished, never before
    constraint session_score_iff_completed
        check ((completed_at is null) = (score is null)),
    constraint session_score_not_negative check (score is null or score >= 0)
);

create table guess (
    id                bigint           generated always as identity primary key,
    session_id        bigint           not null references play_session (id) on delete cascade,
    -- 1-based position within the session; makes replay order explicit
    -- instead of relying on insertion order
    seq               int              not null,
    lat               double precision not null,
    lng               double precision not null,
    matched_target_id bigint           references target (id),
    distance_km       double precision,

    constraint guess_seq_positive check (seq >= 1),
    constraint guess_seq_unique_per_session unique (session_id, seq),
    constraint guess_lat_check check (lat >= -90 and lat <= 90),
    constraint guess_lng_check check (lng >= -180 and lng <= 180),
    -- a guess is a HIT (matched target, no distance feedback) or a MISS
    -- (distance to closest unfound, no target) — exactly one, never both:
    constraint guess_hit_xor_miss
        check ((matched_target_id is null) != (distance_km is null))
);
