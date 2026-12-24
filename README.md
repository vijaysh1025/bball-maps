# Bball Maps

NBA shot charts on Android and iOS. A Kotlin backend pulls games from ESPN's public
API into Postgres once, and serves them through GraphQL. A Kotlin Multiplatform
(Compose) app shows team and player shot charts.

```
backend/   Ktor + graphql-kotlin server, ESPN ingest, Postgres (Flyway migrations)
mobile/    KMP app in clean-architecture layers (Android now; iOS once Xcode is installed): see mobile/README.md
schema/    schema.graphqls exported from the server; the app's Apollo codegen reads it
```

## Prerequisites (macOS)

- JDK 21. Android Studio's bundled one works:
  `export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`
- Postgres 16: `brew install postgresql@16 && brew services start postgresql@16`
- Android SDK (via Android Studio) and an emulator

## 1. Database

```bash
createuser bballmaps --pwprompt   # password: bballmaps
createdb -O bballmaps bballmaps
```

Tables are created by Flyway on first start. Override with `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`.

## 2. Load data

```bash
./gradlew :backend:installDist
cd backend
./build/install/backend/bin/backend ingest teams
./build/install/backend/bin/backend ingest rosters
./build/install/backend/bin/backend ingest season          # whole current season, ~2 min
# or a range: ingest dates 20261201 20261208
```

ESPN is called at most 3 requests a second. Finished games are fetched once and the raw
JSON is kept gzipped in `backend/data/raw/` (`ingest reprocess` rebuilds shots from it).

## 3. Run the API

```bash
cd backend && ./build/install/backend/bin/backend serve
```

- GraphQL: http://localhost:8080/graphql
- GraphiQL: http://localhost:8080/graphiql
- SDL: http://localhost:8080/sdl

`serve` also ingests yesterday's and today's games every 30 minutes, and rosters once a day
(`INGEST_SCHEDULE=false` turns it off).

### Single-game breakdown and "Ask the chart"

Every play of a game (not only shots) is stored in `plays`. Games ingested before this
was added have none yet: fill them from the archive once with

```bash
./build/install/backend/bin/backend ingest reprocess
```

Every screen has an Ask button. It opens a sheet where you ask in plain English; the `ask` query
has Claude pick the screen that answers it (a team or player chart with filters, or a game) using
a directory of this season's teams, players and games. For a question about what happened in a
game, a second call reads that game's play-by-play and returns filters and highlighted plays. It needs Anthropic credentials in
the backend's environment: `ant auth login` (Claude Console sign-in), or set `ANTHROPIC_API_KEY`.
Without them everything else works and the Ask sheet shows an error.

### Game prep: accounts, plans and the schedule

Coaches and players sign in with an emailed 6-digit code and link their account to the real coach
or player they are. Locally no email is sent: the code is printed to the backend log, and while
`DEV_LOGIN_CODES=true` (the local default) the app shows it too. Set `SMTP_HOST` to send real email.

- Admins approve coach links: list their emails in `ADMIN_EMAILS` (comma-separated). An admin's own
  coach link is approved at once. A team's approved coach approves its players in the app.
- From the command line: `backend accounts list` and `backend accounts approve EMAIL`.
- Head coaches come from `ingest rosters`; anyone else on the staff types their name.
- The next games come from `ingest schedule [DAYS]` (default 14 days ahead; `ingest season` runs it
  too, and `serve` refreshes it every 6 hours).

To try both roles on one machine, sign in as a coach on the emulator and as a player on a second
emulator or a phone (with a different email).

After changing the API, refresh the schema the app compiles against:

```bash
curl -s localhost:8080/sdl > schema/schema.graphqls
```

## 4. Run the Android app

```bash
./gradlew :mobile:composeApp:installDebug
```

The emulator reaches the backend at `http://10.0.2.2:8080`. The iOS target uses
`http://localhost:8080`.

## 5. Deploy the API

The `Dockerfile` builds the server for any host that runs containers. It needs a Postgres 16 database, an
SMTP account for sign-in codes and HTTPS in front (most hosts provide it). `.env.example` lists every setting.

```bash
docker build -t bball-maps-api .
docker run --env-file .env -p 8080:8080 -v bballmaps-raw:/data/raw bball-maps-api
```

The image sets `APP_ENV=production`. In production the server:

- refuses to start without a database and email settings, or with `DEV_LOGIN_CODES=true`
- turns off GraphiQL, introspection and `/sdl`, and hides internal error messages
- limits query size, sign-in attempts per address, and Ask questions per user (`ASK_LIMIT_PER_HOUR`)

Setting it up on a host:

1. Load the data once, with the same settings: `docker run --env-file .env -v bballmaps-raw:/data/raw bball-maps-api ingest season`
   (or restore a `pg_dump` of a local database). After that `serve` keeps itself up to date.
2. Point the health check at `/ready` (checks the database), or `/health` (only that the process is up).
3. Run one instance that stays on: ingest runs inside it, and the limits are counted in its memory.
4. Keep `/data/raw` on a disk writable by uid 10001 if you want `ingest reprocess` to work later. Nothing else needs it.
5. `TRUSTED_PROXIES` is the number of proxies in front of the server (1 on most hosts). Too low and
   everyone shares one sign-in limit; too high and callers can dodge it.
6. Some hosts block the usual SMTP ports. Try your email provider's alternative, such as 2587 or 2465.

The mobile app still points at a local server: change `defaultServerBaseUrl` in `mobile/data` to use a hosted one.

## Tests

```bash
./gradlew :backend:test
./gradlew :mobile:domain:jvmTest   # app business rules, no emulator needed
```
