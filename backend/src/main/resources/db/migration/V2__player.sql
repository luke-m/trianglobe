-- A player is an anonymous device identity (SPEC §6). Credentials live in a
-- separate account table (M3) referencing this one, so upgrading to an
-- account keeps the same player row — streaks and history survive.

create table player (
    id         bigint      generated always as identity primary key,
    -- opaque client-generated identifier; arrives via X-Device-Id header in
    -- M1 and moves into the JWT subject in M3. 64 chars fits a UUID with room.
    device_id  varchar(64) not null unique,
    created_at timestamptz not null default now()
);
