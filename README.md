# FinalRound
Generic score tracker for board games

## Architecture

FinalRound is a single-activity Android app built with Jetpack Compose. It follows a layered MVVM structure: Compose screens render state from ViewModels, ViewModels use pure-Kotlin domain logic and talk to repositories, and repositories persist everything on-device with Room.

```mermaid
flowchart TB
    subgraph UI["UI layer · ui/ (Jetpack Compose, Material 3)"]
        direction TB
        Activity["MainActivity<br/>+ ResumeViewModel<br/><i>reopens last game on restart</i>"]
        Nav["FinalRoundNavHost<br/><i>type-safe Destinations</i>"]
        subgraph Screens["Screens (stateless) + ViewModels (StateFlow / UiEvent)"]
            direction LR
            SL["Games list<br/>SessionList"]
            PL["Profiles<br/>ProfileList"]
            PF["Profile form<br/>ProfileForm"]
            NS["New game<br/>NewSession"]
            SE["Score entry<br/>ScoreEntry"]
            FS["Final scores<br/>FinalScore"]
        end
        Theme["FinalRoundTheme<br/><i>brand colors, Fredoka / Nunito</i>"]
        Common["ui/common<br/><i>Scrollbar, UiEvent, VM factory</i>"]
    end

    subgraph Domain["Domain layer · domain/ (pure Kotlin, no Android)"]
        direction LR
        Models["Models<br/><i>GameProfile, GameSession,<br/>ScoreKey, WinRule</i>"]
        Rules["Validation<br/><i>ProfileValidator,<br/>PlayerListValidator,<br/>NameRules, SessionNameRules</i>"]
        Logic["Logic<br/><i>SessionFactory, ScoreCalculator,<br/>ScoreGrid, ScoreInput,<br/>SessionGrouping, Sorting</i>"]
    end

    subgraph Data["Data layer · data/"]
        direction TB
        Repos["Repositories (interfaces)<br/><i>ProfileRepository · SessionRepository ·<br/>AppStateRepository</i>"]
        RoomRepos["Room implementations<br/>+ entity ⇄ domain mappers"]
        DB[("Room database<br/>finalround.db<br/><i>profiles, sessions, players,<br/>categories, score_entries, app_state</i>")]
    end

    DI["di/AppContainer<br/><i>manual DI: one database,<br/>lazily created repositories</i>"]
    Fonts(["Google Play services<br/>font provider"])

    Activity --> Nav --> Screens
    Screens --> Theme
    Screens --> Common
    Screens -- "validate, calculate,<br/>build sessions" --> Domain
    Screens -- "observe Flows,<br/>save / update" --> Repos
    Repos --> RoomRepos --> DB
    RoomRepos --> Models
    DI -. provides .-> Repos
    DI -. injected via<br/>appViewModelFactory .-> Screens
    Theme -. downloads fonts .-> Fonts
```

### Layers

- **UI (`ui/`)**: each screen is a stateless composable plus a ViewModel that exposes a `StateFlow` UI state and one-shot `UiEvent`s (navigation, snackbars, save failures with retry). `FinalRoundNavHost` wires the six destinations; `ResumeViewModel` reopens an in-progress game after the app is restarted.
- **Domain (`domain/`)**: plain Kotlin with no Android dependencies, so it is covered by fast JVM unit and Kotest property tests. It holds the models, all validation rules, score calculation and ranking (per the profile's "Winner is…" rule), and helpers like the score-cell input mask and session grouping.
- **Data (`data/`)**: repository interfaces backed by Room. Score edits are written straight to the database, so nothing is lost if the app is killed. Schema changes go through checked-in migrations (`app/schemas/`), never destructive ones.
- **DI (`di/AppContainer`)**: a small manual container, created by `FinalRoundApplication`, that ViewModel factories read their repositories from.
