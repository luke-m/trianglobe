-- Spec 006: region hints instead of miss distance.

-- Every target knows its country (ISO 3166-1 numeric, three digits); region and
-- continent follow from it (UN M49) and are never stored.
alter table target add column country_code char(3);

-- Back-fill: the only content that exists anywhere is the sample puzzle
-- (production is wiped on every deploy, spec 006 Q10). Its cities are filled
-- in by name. Any other target stays null, and the NOT NULL below then fails
-- the migration loudly instead of guessing a country.
update target set country_code = case name
    when 'Kinshasa' then '180'
    when 'Paris'    then '250'
    when 'Abidjan'  then '384'
    when 'Montreal' then '124'
    when 'Dakar'    then '686'
end;

alter table target alter column country_code set not null;
alter table target add constraint target_country_code_check
    check (country_code ~ '^[0-9]{3}$');

-- Every guess remembers the country it landed in (null: open sea, or an area
-- without a country code) — partial points are computed from it at the end.
-- A miss also stores the hint it got, so a reload shows the same hint even if
-- the border data changes later (spec 006 AC 9).
alter table guess
    add column tap_country    char(3),
    add column hint_level     varchar(16),
    add column hint_area_code varchar(8);

-- Misses from before this migration (local data only) never got a hint;
-- they are recorded as "cold" rather than deleted.
update guess set hint_level = 'NONE' where matched_target_id is null;

alter table guess
    add constraint guess_tap_country_check
        check (tap_country is null or tap_country ~ '^[0-9]{3}$'),
    add constraint guess_hint_level_check
        check (hint_level in ('COUNTRY', 'REGION', 'CONTINENT', 'NONE')),
    -- a hint exactly for a miss, never for a hit (as hit-XOR-miss in V3)
    add constraint guess_hint_iff_miss
        check ((hint_level is null) = (matched_target_id is not null)),
    -- an area exactly when the hint names one: every level but NONE
    add constraint guess_hint_area_iff_named
        check ((hint_area_code is null) = (hint_level is null or hint_level = 'NONE'));
