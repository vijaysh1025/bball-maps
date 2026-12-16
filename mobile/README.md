# Mobile app

A Kotlin Multiplatform (Compose) app, split into clean-architecture layers. Each layer is its own
Gradle module, so a wrong dependency fails the build instead of slipping through review.

```
composeApp/     the app: Android Activity, iOS entry point, Koin wiring (di/AppModules.kt)
presentation/   screens, ViewModels, navigation, Ask sheet
designsystem/   Midnight Navy theme, filter sheet components, court drawing
data/           Apollo GraphQL client, mappers, repository implementations
domain/         models, repository interfaces, use cases (plain Kotlin)
core/           AppResult / AppError
```

Dependencies only point inwards:

```
composeApp   → presentation, data, (domain, core)
presentation → domain, designsystem, core
data         → domain, core
domain       → core
core         → nothing
```

- `domain` and `core` have no Android, Compose or GraphQL in them. They build for the JVM and iOS,
  so their tests run without an emulator: `./gradlew :mobile:domain:jvmTest`.
- Apollo and its generated types stay internal to `data`; its one public entry point is `DataRepositories`, whose repositories return
  domain models wrapped in `AppResult`, and `AppError.message` is what the screens show.
- ViewModels call use cases, never repositories or the network. Rules such as which plays a game
  filter keeps, what an Ask answer opens, and how a screen is described to Claude live in use cases.
- Only `composeApp` knows every layer. It starts Koin, which builds the repositories, use cases and
  ViewModels; screens get their ViewModel with `koinViewModel()`.

## Adding a feature

1. Domain: the model, a method on a repository interface, and a use case.
2. Data: the GraphQL operation in `data/src/commonMain/graphql`, a mapper to the domain model, the
   repository method.
3. Presentation: a ViewModel that takes the use case, and the screen.
4. composeApp: register the new use case and ViewModel in `di/AppModules.kt`.
