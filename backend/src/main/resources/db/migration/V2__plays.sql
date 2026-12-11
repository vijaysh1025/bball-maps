-- Every ESPN play of a game, in order: shots, free throws, rebounds, turnovers, fouls,
-- substitutions and so on. Field-goal attempts also have a row in shots with the same id.
create table plays (
    id             text primary key, -- ESPN play id
    game_id        text    not null references games (id),
    seq            int     not null, -- ESPN sequenceNumber, increases through the game
    period         int     not null,
    clock          text    not null,
    team_id        text,
    athlete_id     text,             -- first participant: shooter, rebounder, fouler...
    type           text    not null,
    text           text    not null,
    scoring_play   boolean not null,
    score_value    int     not null,
    shooting_play  boolean not null,
    points_attempted int   not null,
    home_score     int     not null,
    away_score     int     not null
);
create index plays_game on plays (game_id, seq);
