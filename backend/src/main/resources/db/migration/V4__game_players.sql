-- Who played in each game, from the box score: whether they started and their minutes.
-- Used to tell a team's starters from its bench. Games ingested earlier need `ingest reprocess`.
create table game_players (
    game_id   text    not null references games (id),
    player_id text    not null,
    team_id   text    not null,
    starter   boolean not null,
    minutes   int,
    primary key (game_id, player_id)
);
create index game_players_team on game_players (team_id, game_id);
