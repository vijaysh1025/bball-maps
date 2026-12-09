# Bball Maps

NBA shot charts on Android and iOS. A Kotlin backend pulls games from ESPN's public
API into Postgres once, and serves them through GraphQL. A Kotlin Multiplatform
(Compose) app shows team and player shot charts.

```
backend/   Ktor + graphql-kotlin server, ESPN ingest, Postgres (Flyway migrations)
mobile/    KMP app: composeApp (Android now; iOS once Xcode is installed)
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

Tables are created by Flyway on first start. Override with `DB_URL`, `DB_USER`, `DB_PASSWORD`.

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

`serve` also ingests yesterday's and today's games every 30 minutes
(`INGEST_SCHEDULE=false` turns it off).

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

## Tests

```bash
./gradlew :backend:test
```
