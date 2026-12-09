create extension if not exists pg_trgm;

create table teams (
    id           text primary key,
    abbreviation text not null,
    display_name text not null,
    short_name   text not null,
    location     text not null,
    color        text,
    alt_color    text,
    logo_url     text,
    conference   text,
    updated_at   timestamptz not null default now()
);

create table players (
    id           text primary key,
    full_name    text not null,
    position     text,
    jersey       text,
    headshot_url text,
    team_id      text references teams (id),
    updated_at   timestamptz not null default now()
);
create index players_name_trgm on players using gin (full_name gin_trgm_ops);
create index players_team on players (team_id);

create table games (
    id           text primary key,
    start_time   timestamptz not null,
    game_date    date        not null, -- US Eastern date the game was played
    season       int         not null, -- ESPN season year: 2027 = 2026-27
    season_type  int         not null, -- 1 pre, 2 regular, 3 post, 5 play-in
    status       text        not null,
    home_team_id text        not null references teams (id),
    away_team_id text        not null references teams (id),
    home_score   int,
    away_score   int,
    ingested_at  timestamptz
);
create index games_pending on games (status, ingested_at);
create index games_date on games (game_date);

-- One row per field-goal attempt. Free throws are not stored.
-- x, y are court feet: x 0..50 across, y from the baseline (ESPN y + 4.25).
create table shots (
    id               text primary key, -- ESPN play id
    game_id          text    not null references games (id),
    season           int     not null,
    season_type      int     not null,
    game_date        date    not null,
    team_id          text    not null,
    opponent_id      text    not null,
    is_home          boolean not null,
    shooter_id       text    not null,
    assister_id      text,
    period           int     not null,
    clock            text    not null,
    x                real    not null,
    y                real    not null,
    distance_ft      int,
    made             boolean not null,
    points_attempted int     not null,
    points           int     not null,
    shot_type        text    not null,
    zone             text    not null
);
create index shots_shooter on shots (shooter_id, season, season_type);
create index shots_team on shots (team_id, season, season_type);
create index shots_season on shots (season, season_type);
create index shots_game on shots (game_id);
