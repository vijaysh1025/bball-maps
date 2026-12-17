-- Accounts linked to real coaches and players, game plans with defensive assignments,
-- and who has looked at each plan.

create table users (
    id         bigserial primary key,
    email      text not null unique, -- stored lower-case
    created_at timestamptz not null default now()
);

-- One-time sign-in codes, emailed (printed to the log locally). Only a hash is kept.
create table login_codes (
    id         bigserial primary key,
    email      text        not null,
    code_hash  text        not null,
    expires_at timestamptz not null,
    attempts   int         not null default 0,
    used_at    timestamptz,
    created_at timestamptz not null default now()
);
create index login_codes_email on login_codes (email, created_at desc);

-- Bearer tokens for the app. Only a hash is kept.
create table sessions (
    token_hash   text primary key,
    user_id      bigint      not null references users (id) on delete cascade,
    expires_at   timestamptz not null,
    created_at   timestamptz not null default now()
);

-- Coaching staff from ESPN's roster endpoint (usually only the head coach).
create table coaches (
    id         text primary key,
    full_name  text not null,
    team_id    text references teams (id),
    updated_at timestamptz not null default now()
);

-- Who a user is in real life. A user has at most one active (pending or approved) link.
-- person_id is a players.id for a player, a coaches.id (or null for unlisted staff) for a coach.
create table account_links (
    id           bigserial primary key,
    user_id      bigint not null references users (id) on delete cascade,
    role         text   not null check (role in ('COACH', 'PLAYER')),
    team_id      text   not null references teams (id),
    person_id    text,
    display_name text   not null,
    status       text   not null check (status in ('PENDING', 'APPROVED', 'REJECTED', 'REMOVED')),
    decided_by   bigint references users (id),
    created_at   timestamptz not null default now(),
    decided_at   timestamptz
);
create unique index account_links_one_active_per_user on account_links (user_id)
    where status in ('PENDING', 'APPROVED');
create unique index account_links_one_active_per_person on account_links (role, person_id)
    where status in ('PENDING', 'APPROVED') and person_id is not null;
create index account_links_team on account_links (team_id, status);

create table game_plans (
    id           bigserial primary key,
    team_id      text   not null references teams (id),
    game_id      text   not null references games (id),
    status       text   not null check (status in ('DRAFT', 'SUBMITTED')),
    created_by   bigint not null references users (id),
    created_at   timestamptz not null default now(),
    updated_at   timestamptz not null default now(),
    submitted_at timestamptz,
    unique (team_id, game_id)
);

-- One row per player of ours in the plan: their position and whom they defend.
create table plan_assignments (
    plan_id               bigint not null references game_plans (id) on delete cascade,
    player_id             text   not null references players (id),
    position              text check (position in ('PG', 'SG', 'SF', 'PF', 'C')),
    primary_opponent_id   text references players (id),
    secondary_opponent_id text references players (id),
    primary key (plan_id, player_id)
);

create table plan_views (
    plan_id         bigint not null references game_plans (id) on delete cascade,
    user_id         bigint not null references users (id) on delete cascade,
    first_viewed_at timestamptz not null default now(),
    last_viewed_at  timestamptz not null default now(),
    view_count      int not null default 1,
    primary key (plan_id, user_id)
);

create index shots_assister on shots (assister_id);
