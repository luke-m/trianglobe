-- Content aggregate: a daily puzzle and its five hidden targets (SPEC §6).
-- A target is a generic named point — "city" is content, not schema, so the
-- model already fits countries/rivers/landmarks later without a migration.

create table puzzle (
    id                 bigint generated always as identity primary key,
    date               date             not null unique,
    question_text      text             not null,
    source_note        text             not null,
    as_of_date         date             not null,
    bullseye_radius_km double precision not null,
    status             varchar(16)      not null,
    -- status lives as text + check, not a Postgres enum type: altering an
    -- enum later needs special-cased DDL, a check constraint is just replaced
    constraint puzzle_status_check
        check (status in ('DRAFT', 'SCHEDULED', 'PUBLISHED'))
);

create table target (
    id        bigint           generated always as identity primary key,
    -- cascade: targets have no life of their own — deleting a puzzle in the
    -- admin area (M4) must not leave orphaned answer points behind
    puzzle_id bigint           not null references puzzle (id) on delete cascade,
    name      text             not null,
    lat       double precision not null,
    lng       double precision not null,
    rank      int              not null,

    constraint target_lat_check
        check (lat >= -90 and lat <= 90),

    constraint target_lng_check
        check (lng >= -180 and lng <= 180),

    constraint target_rank_check
        check (rank between 1 and 5),
    
    constraint target_puzzle_rank_unique unique (puzzle_id, rank)
);
