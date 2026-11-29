# Design Document: board-game-score-tracker

## Overview

FinalRound is a single-module, offline-only Android app written in Kotlin with Jetpack Compose. It stores Game_Profiles and Game_Sessions in a local Room (SQLite) database, which is the single source of truth for all persistent state. ViewModels expose UI state as `StateFlow`s that come from Room `Flow` queries. Every Score_Entry change is written to the database right away.

All rules that can be expressed as pure functions live in a plain-Kotlin `domain` package with no Android dependencies. That covers validation, score input parsing, Stepper arithmetic, totals, winner selection, and list sorting. This keeps the logic fast to test with property-based tests on the JVM, and keeps the Compose and Room layers thin.

### Key design decisions

| Decision | Rationale |
|---|---|
| Kotlin + Jetpack Compose + Material 3 | Current standard Android UI toolkit. Built-in semantics support covers the accessibility requirements (4.4, 5.7). |
| Room as the only persistence technology | Durable across process death, force-stop, and reboot (Req 6). Transactions keep multi-table writes atomic. A single store keeps the app simple. |
| Sessions snapshot profile data | A Game_Session copies the name, categories, Round_Mode, and Round_Count when it starts (3.1). Later profile edits or deletions cannot affect it (2.4, 2.7). |
| "Last open session" stored in Room, not only in `SavedStateHandle` | Android drops saved instance state when the task is removed, the app is force-stopped, or the device reboots ([Saved State module for ViewModel](https://developer.android.com/topic/libraries/architecture/viewmodel/viewmodel-savedstate)). Req 6.3 must also hold after those events, so the open session id is persisted. |
| Win rule modeled as a strategy (`WinRule`) with one value today, `HIGHEST_WINS` | Keeps the requirements as written (highest total wins). Adding `LOWEST_WINS` later means adding an enum value, a form field, and one comparator. The calculator, Final_Score_Screen, and schema do not need restructuring. |
| Empty Score_Entry represented as `null` | Lets the app tell "not entered" apart from "0" for the empty-entry prompt (8.3). The value counts as 0 in totals (8.2). |
| Manual DI (a small `AppContainer`) instead of Hilt | The app has one database and a few repositories. Manual wiring avoids annotation processing and setup overhead. |
| Kotest property module used from JUnit 4 tests | Kotest's property framework works without the Kotest runner ([Kotest property testing](https://kotest.io/docs/proptest/property-based-testing.html)). That avoids JUnit 5 setup in Android Gradle. |

### Research notes

- Saved state is tied to the task stack and is lost on force-stop, removal from recents, or reboot. Only disk persistence survives those events. Source: [Saved State module for ViewModel](https://developer.android.com/topic/libraries/architecture/viewmodel/viewmodel-savedstate). This is why Room holds the "last open session" marker. `SavedStateHandle` is used only for transient UI state, such as unsaved form text.
- Compose separates system-initiated process death from a user dismissing the app. Losing in-progress form text after a user dismissal is acceptable. Source: [Save UI state in Compose](https://developer.android.com/develop/ui/compose/state-saving). Unsaved Game_Profile and Player forms therefore use `rememberSaveable`/`SavedStateHandle` only. Score entries are written straight to Room.
- Kotest property tests run 1000 iterations by default, and the count can be set through `PropTestConfig`. Sources: [Property Test Functions](https://kotest.io/docs/proptest/property-test-functions.html), [Configuration](https://kotest.io/docs/proptest/property-test-config.html).

Content was rephrased for compliance with licensing restrictions.

## Architecture

```mermaid
flowchart TB
    subgraph UI["ui (Jetpack Compose)"]
        PL[ProfileListScreen]
        PF[ProfileFormScreen]
        SL[SessionListScreen]
        NS[NewSessionScreen<br/>player entry]
        SE[ScoreEntryScreen]
        FS[FinalScoreScreen]
    end
    subgraph VM["ViewModels (StateFlow)"]
        PLVM[ProfileListViewModel]
        PFVM[ProfileFormViewModel]
        SLVM[SessionListViewModel]
        NSVM[NewSessionViewModel]
        SEVM[ScoreEntryViewModel]
        FSVM[FinalScoreViewModel]
    end
    subgraph DOMAIN["domain (pure Kotlin, no Android deps)"]
        V[ProfileValidator / PlayerListValidator]
        SI[ScoreInput<br/>parse + stepper]
        SC[ScoreCalculator + WinRule]
        SO[Sorting]
        SF[SessionFactory]
    end
    subgraph DATA["data"]
        PR[ProfileRepository]
        SR[SessionRepository]
        AR[AppStateRepository]
        DB[(Room: FinalRoundDatabase)]
    end
    UI --> VM
    VM --> DOMAIN
    VM --> DATA
    PR --> DB
    SR --> DB
    AR --> DB
```

### Layers

- **ui**: Compose screens and a single `NavHost`. Screens are stateless and take a UI state object plus event lambdas.
- **ViewModels**: One per screen. They combine repository flows with domain functions and turn UI events into repository calls. They catch persistence exceptions and surface them as one-shot error events.
- **domain**: Data classes and pure functions. The domain has no knowledge of Room or Compose.
- **data**: Room entities, DAOs, mappers between entities and domain models, and repositories. The repositories are the Profile_Store and Session_Store from the glossary.

### Navigation

```mermaid
flowchart LR
    Start{{App launch}} -->|last_open_session_id set and session in progress| SE
    Start -->|otherwise| SL
    SL[Sessions list] --> PL[Profiles list]
    PL --> PF[Profile form<br/>create / edit]
    PL --> NS[New session<br/>add players]
    NS -->|persist session| SE[Score entry]
    SL -->|in-progress session| SE
    SL -->|finished session| FS[Final score]
    SE -->|Who Won| FS
    FS -->|Edit scores| SE
```

Routes (type-safe Navigation Compose routes with `@Serializable` route classes):

| Route | Args |
|---|---|
| `SessionList` | none (start destination) |
| `ProfileList` | none |
| `ProfileForm` | `profileId: Long?` (null = create) |
| `NewSession` | `profileId: Long` |
| `ScoreEntry` | `sessionId: Long` |
| `FinalScore` | `sessionId: Long` |

Navigation Compose stores the route arguments in each destination's `SavedStateHandle`. The back stack survives system-initiated process death. Req 6.3 must also hold after a full restart (force-stop, reboot). For that case, `MainActivity` reads `AppStateRepository.lastOpenSessionId` once at startup. If it points to an in-progress session, the activity pushes `ScoreEntry(sessionId)` on top of `SessionList`.

### Restore-on-restart sequence (Req 6.3)

```mermaid
sequenceDiagram
    participant U as User
    participant SE as ScoreEntryViewModel
    participant AR as AppStateRepository
    participant DB as Room
    participant MA as MainActivity (next launch)
    U->>SE: opens ScoreEntry(sessionId)
    SE->>AR: setLastOpenSession(sessionId)
    AR->>DB: UPSERT app_state
    Note over U,DB: Process killed / phone restarted
    MA->>AR: lastOpenSessionId()
    AR->>DB: SELECT app_state + session status
    DB-->>MA: sessionId (IN_PROGRESS)
    MA->>MA: navigate SessionList -> ScoreEntry(sessionId)
```

`lastOpenSessionId` is cleared when the user leaves the Score_Entry_Screen on purpose: Back, or Who Won going to the Final_Score_Screen. It is also cleared when that session is deleted. Leaving the app with Home or recents does not clear it.

## Components and Interfaces

### Domain: models

The domain models are described in [Data Models](#data-models).

### Domain: `ProfileValidator`

```kotlin
object ProfileValidator {
    const val NAME_MAX = 50
    const val CATEGORY_NAME_MAX = 40
    const val CATEGORIES_MIN = 1
    const val CATEGORIES_MAX = 30
    val ROUND_COUNT_RANGE = 1..20

    fun validate(draft: ProfileDraft): ProfileValidationResult
}

data class ProfileValidationResult(
    val nameError: NameError?,                       // EMPTY, TOO_LONG
    val categoryCountError: CountError?,             // TOO_FEW, TOO_MANY
    val categoryErrors: Map<Int, CategoryError>,     // index -> EMPTY, TOO_LONG, DUPLICATE
    val roundCountError: RoundCountError?,           // MISSING, OUT_OF_RANGE (only when ROUND_BASED)
) { val isValid: Boolean }
```

- The validator trims names before checking length (1.2, 1.4).
- Duplicate check: `trim().lowercase(Locale.ROOT)`. Every category in a colliding group gets `DUPLICATE` (1.5).
- `roundCountError` is checked only when `roundMode == ROUND_BASED` (1.7). For `SINGLE_TALLY` the stored Round_Count is ignored and saved as `null`. Round_Count text must match `[+-]?[0-9]+` (ASCII digits only) before conversion; other Unicode digits such as fullwidth `１０` give `OUT_OF_RANGE`.
- Length counts Unicode code points (`String.codePointCount`), so emoji count as one character.

### Domain: `PlayerListValidator`

```kotlin
object PlayerListValidator {
    const val NAME_MAX = 30
    val PLAYER_COUNT_RANGE = 1..12
    fun validate(names: List<String>): PlayerValidationResult  // countError + per-index EMPTY/TOO_LONG/DUPLICATE
}
```

This validator follows the same trimming and duplicate rules as `ProfileValidator` (3.2–3.4). Both use a shared helper, `NameRules.normalize(s) = s.trim().lowercase(Locale.ROOT)`.

### Domain: `ScoreInput`

```kotlin
object ScoreInput {
    const val MIN = -9999
    const val MAX = 9999

    sealed interface ParseResult {
        data class Valid(val value: Int?) : ParseResult   // null = cleared to empty
        data object NotInteger : ParseResult
        data object OutOfRange : ParseResult
    }

    fun parse(text: String): ParseResult
    fun increment(current: Int?): Int = clamp((current ?: 0) + 1)   // 5.2, 5.4, 5.5
    fun decrement(current: Int?): Int = clamp((current ?: 0) - 1)   // 5.3, 5.4, 5.5
    private fun clamp(v: Int) = v.coerceIn(MIN, MAX)
}
```

- `parse` trims the text. Blank text gives `Valid(null)`, which clears the cell to an empty Score_Entry. The text must match `^[+-]?\d+$` to be an integer, otherwise the result is `NotInteger`. A partial entry such as `"-"` counts as `NotInteger`. An integer outside the range gives `OutOfRange`. Before any numeric conversion, a digit string longer than 4 digits (ignoring leading zeros) is classified as `OutOfRange`, so very long input never overflows (5.1, 5.6).
- The Compose field uses `KeyboardType.Number` (5.1). Some keyboards cannot type a minus sign on that layout. For those, the Stepper is still a way to reach negative values.

### Domain: `ScoreCalculator` and `WinRule`

```kotlin
enum class WinRule { HIGHEST_WINS /* future: LOWEST_WINS */ ;
    val totalComparator: Comparator<Int> get() = when (this) {
        HIGHEST_WINS -> reverseOrder()
    }
}

data class PlayerResult(
    val player: Player,
    val total: Int,                                 // max |total| = 9999*30*20 = 5,999,400, fits Int
    val categorySubtotals: Map<CategoryId, Int>,    // 8.6
    val isWinner: Boolean,
)

data class SessionResult(
    val ranked: List<PlayerResult>,   // ordered best -> worst per WinRule, ties by player position (8.5)
    val winners: Set<PlayerId>,       // all players sharing best total (8.7, 8.8)
    val emptyEntryCount: Int,         // 8.3
)

object ScoreCalculator {
    fun calculate(session: GameSession): SessionResult
}
```

- `total` = sum of a player's non-null entries, with null counted as 0 (8.2). Totals use `Int` because the largest possible magnitude, 9999 × 30 × 20 = 5,999,400, fits easily.
- Ranking sorts with `winRule.totalComparator` first, then player position. This makes the order deterministic, and the set of winners does not depend on the tie-break.
- Winners are the players whose total equals the best total under the rule. With 1+ players there is always at least one winner.
- The calculator does not change the session. Marking the session finished is a repository call made by the ViewModel (8.4).

### Domain: `Sorting`

```kotlin
object Sorting {
    fun profilesByName(profiles: List<ProfileSummary>, collator: Collator): List<ProfileSummary>  // 2.1
    fun sessionsNewestFirst(sessions: List<SessionSummary>): List<SessionSummary>                  // 7.1
}
```

- Profiles are sorted with `java.text.Collator` at `PRIMARY`/`SECONDARY` strength for the device locale, so "apple" sorts next to "Apple". Ties break on id.
- Sessions sort by `createdAt` descending, with ties broken by id descending.

### Domain: `SessionFactory`

```kotlin
object SessionFactory {
    fun create(profile: GameProfile, playerNames: List<String>, createdAt: Instant): NewSession
}
```

`create` copies the profile name, categories in order, Round_Mode, Round_Count, and win rule (3.1). It trims player names. It then builds one empty Score_Entry (`value = null`) per Player × Category × Round (3.5). Rounds are `1..roundCount` for round-based sessions. Single-tally sessions use one implicit round, number `1`, so storage and calculation follow a single code path.

### Data: repositories (Profile_Store, Session_Store)

```kotlin
interface ProfileRepository {                       // Profile_Store
    fun observeProfiles(): Flow<List<ProfileSummary>>
    suspend fun get(id: ProfileId): GameProfile?
    suspend fun save(profile: GameProfile): ProfileId     // insert or replace incl. categories, one transaction (1.9, 2.3)
    suspend fun delete(id: ProfileId)                     // sessions untouched (2.6, 2.7)
}

interface SessionRepository {                       // Session_Store
    fun observeSessions(): Flow<List<SessionSummary>>
    fun observeSession(id: SessionId): Flow<GameSession?>
    suspend fun get(id: SessionId): GameSession?
    suspend fun create(session: NewSession): SessionId    // session + categories + players + all empty entries, one transaction (3.5)
    suspend fun setScore(id: SessionId, key: ScoreKey, value: Int?)   // single-row UPDATE (6.1)
    suspend fun setStatus(id: SessionId, status: SessionStatus)       // 8.4, 8.9
    suspend fun delete(id: SessionId)                     // cascades to children (7.5)
}

interface AppStateRepository {
    suspend fun lastOpenSessionId(): SessionId?           // returns only if session exists and IN_PROGRESS
    suspend fun setLastOpenSession(id: SessionId?)
}
```

Room implementations run on Room's own query executor. Repository functions throw on SQLite failure, and ViewModels catch the error (see Error Handling).

### ViewModels and screens

| Screen / ViewModel | Responsibilities | Requirements |
|---|---|---|
| `ProfileListScreen` / `ProfileListViewModel` | Sorted list of profiles. Actions: create, edit, start session, delete. Deletion goes through a confirmation `AlertDialog`. | 2.1, 2.5, 2.6 |
| `ProfileFormScreen` / `ProfileFormViewModel` | Edits a `ProfileDraft` held in `SavedStateHandle`. Fields: name, category list with add/remove/reorder, Round_Mode segmented button, Round_Count field shown only for round-based profiles. On save it runs `ProfileValidator`, shows per-field `supportingText` errors, and stays put if any are invalid. | 1.1–1.10, 2.2, 2.3 |
| `NewSessionScreen` / `NewSessionViewModel` | Player name list (add/remove, 1–12). On confirm it validates, calls `SessionFactory.create` and `SessionRepository.create`, then navigates to `ScoreEntry`. | 3.1–3.6 |
| `ScoreEntryScreen` / `ScoreEntryViewModel` | Score grid, round switcher, "Who Won" button, empty-entry dialog. Marks the session as last open on entry and clears it on intentional exit. | 4.1–4.6, 5.x, 6.1, 6.3, 6.6, 8.1–8.4 |
| `FinalScoreScreen` / `FinalScoreViewModel` | Ranked totals, per-category subtotals, winner/tie badges, "Edit scores" action. | 8.5–8.9 |
| `SessionListScreen` / `SessionListViewModel` | Sessions newest first, with game name, players, date, and status chip. Tapping opens the right screen. Deletion goes through a confirmation dialog. | 7.1–7.5 |

#### Category reordering (1.6)

Each category row has "Move up" and "Move down" icon buttons with content descriptions such as "Move Green Card points up". Drag-and-drop is left out. Buttons are accessible without extra work and keep the code simple. The reorder logic is a pure function on the draft list: `CategoryOrdering.moveUp(list, index)` / `moveDown(list, index)`. Moving the first item up or the last item down returns the list unchanged.

#### Draft mapping (2.2)

`ProfileDraftMapper.toDraft(profile)` pre-fills the edit form. `ProfileDraftMapper.toProfile(draft, id, existingCategoryIds)` runs only after validation succeeds. It trims names and parses Round_Count.

#### Score grid model (4.1, 4.2, 4.5)

`ScoreGrid.cellsFor(session, round): List<List<ScoreKey>>` returns one row per Player in player order. Each row has one key per Scoring_Category in session order. The screen renders exactly this model. `A11yLabels.cell(player, category, round?)`, `A11yLabels.increment(...)`, and `A11yLabels.decrement(...)` build the screen reader strings (4.4, 5.7).

#### Session name

- A session can have an optional name (e.g. "Friday night rematch"), entered on the new-session screen above the player list. It is trimmed, blank means none, and it is limited to 50 characters (`SessionNameRules`).
- Stored in `sessions.session_name` (nullable, schema v2, added by `AutoMigration(1, 2)`).
- `GameSession.title` / `SessionSummary.title` is the session name, falling back to the game name. It is the title on the session list, score entry, and final score screens. A named session's list row also shows the game name.

#### Score entry layout (4.1–4.6)

- Rows are Scoring_Categories and columns are Players. The grid is a horizontally scrollable `LazyColumn`: each row is a `Row` with a sticky category name and one `ScoreCell` per player. With 12 players it scrolls horizontally, and with 30 categories it scrolls vertically. The screen transposes the player-major `ScoreGrid.cellsFor` output for display.
- Round-based sessions stack every round in one `LazyColumn` under the sticky player header: a "Round k of N" heading, that round's category rows, then a "Round k subtotal" row with each player's running total through round k (empty = 0). The last round has no subtotal row, so the final totals stay hidden until Who Won (4.3, 4.6). `ScoreEntryViewModel.roundsFor` builds this.
- No Player_Totals are shown on this screen (4.6); per-round subtotals of non-final rounds are allowed. The "Who Won" button sits in a bottom bar (8.1).

#### `ScoreCell` composable (Req 5)

```kotlin
@Composable
fun ScoreCell(
    playerName: String,
    categoryName: String,
    storedValue: Int?,
    onValueCommitted: (Int?) -> Unit,
)
```

- It holds local `text` state, seeded from `storedValue`. The state transition is a pure reducer, `ScoreCellState.onTextChanged(state, text): ScoreCellState`, where `ScoreCellState(text, storedValue, error)`. On each text change the reducer calls `ScoreInput.parse`:
  - `Valid(v)`: clears the error and calls `onValueCommitted(v)`.
  - `NotInteger` / `OutOfRange`: shows `isError = true` with inline supporting text such as "Whole number from −9999 to 9999". It does not commit, so the stored value stays at the last valid value (5.6).
- The rocker Stepper is two `IconButton`s, − and +, stacked beside the field. Each has `Modifier.minimumInteractiveComponentSize()` (48dp) (5.7). The buttons apply `ScoreInput.decrement/increment` to the stored value and commit the result. That updates the text and clears any inline error.
- Semantics:
  - The field's `contentDescription` is "Score for {player}, {category}", with ", round {k}" added for round-based sessions (4.4).
  - The buttons' descriptions are "Increase {player} {category} by 1" and "Decrease {player} {category} by 1" (5.7).

#### Who Won flow (8.2–8.4)

```mermaid
sequenceDiagram
    participant U as User
    participant VM as ScoreEntryViewModel
    participant C as ScoreCalculator
    participant R as SessionRepository
    U->>VM: onWhoWon()
    VM->>C: calculate(session)
    alt emptyEntryCount > 0
        VM-->>U: dialog "N scores are empty. Empty scores count as 0." [Continue] [Back to scores]
        U->>VM: Continue
    end
    VM->>R: setStatus(FINISHED)
    VM->>R: setLastOpenSession(null)
    VM-->>U: navigate FinalScore(sessionId)
```

The Final_Score_Screen recalculates through `ScoreCalculator` from the stored session each time it is shown. Results are never stored, so they cannot drift from the scores. "Edit scores" sets the status to `IN_PROGRESS`, sets the session as last open, and navigates to `ScoreEntry`, popping `FinalScore` (8.9).

#### Score persistence timing (6.1)

`onValueCommitted` calls `viewModelScope.launch { sessionRepository.setScore(...) }` right away, with no debounce. The write is one indexed `UPDATE` on a small local table, which takes milliseconds. That stays well within the 1-second limit and leaves no window where a typed value exists only in memory. A per-cell `Mutex`/conflated channel in the ViewModel serializes writes for the same cell, so fast Stepper taps reach the database in order.

## Data Models

### Domain models

```kotlin
@JvmInline value class ProfileId(val value: Long)
@JvmInline value class SessionId(val value: Long)
@JvmInline value class CategoryId(val value: Long)
@JvmInline value class PlayerId(val value: Long)

enum class RoundMode { SINGLE_TALLY, ROUND_BASED }
enum class SessionStatus { IN_PROGRESS, FINISHED }

data class ScoringCategory(val id: CategoryId, val name: String)  // list order = display order

data class GameProfile(
    val id: ProfileId?,                    // null before first save
    val name: String,
    val categories: List<ScoringCategory>, // ordered
    val roundMode: RoundMode,
    val roundCount: Int?,                  // non-null iff ROUND_BASED
    val winRule: WinRule = WinRule.HIGHEST_WINS,
)

data class ProfileDraft(                   // raw form input, may be invalid
    val name: String,
    val categoryNames: List<String>,
    val roundMode: RoundMode,
    val roundCountText: String,
)

data class Player(val id: PlayerId, val name: String)     // list order = entry order

data class ScoreKey(val playerId: PlayerId, val categoryId: CategoryId, val round: Int)

data class GameSession(
    val id: SessionId,
    val sourceProfileId: ProfileId?,       // informational; null if profile deleted
    val gameName: String,                  // snapshot
    val categories: List<ScoringCategory>, // snapshot, ordered (session-scoped ids)
    val roundMode: RoundMode,              // snapshot
    val roundCount: Int?,                  // snapshot
    val winRule: WinRule,                  // snapshot
    val players: List<Player>,             // ordered
    val scores: Map<ScoreKey, Int?>,       // exactly one key per player × category × round; null = empty
    val status: SessionStatus,
    val createdAt: Instant,
) {
    val rounds: IntRange get() = 1..(roundCount ?: 1)
}
```

Invariant: `scores.keys` equals `players × categories × rounds` exactly. `SessionFactory` establishes it, and nothing adds or removes players or categories after a session starts.

### Room schema

```mermaid
erDiagram
    profiles ||--o{ profile_categories : has
    profiles |o--o{ sessions : "source (SET NULL)"
    sessions ||--o{ session_categories : has
    sessions ||--o{ session_players : has
    sessions ||--o{ score_entries : has
    session_players ||--o{ score_entries : ""
    session_categories ||--o{ score_entries : ""
    app_state |o--o| sessions : "last open"

    profiles {
        long id PK
        text name
        text round_mode
        int round_count "nullable"
        text win_rule
    }
    profile_categories {
        long id PK
        long profile_id FK "CASCADE"
        int position
        text name
    }
    sessions {
        long id PK
        long source_profile_id FK "nullable, SET NULL"
        text game_name
        text round_mode
        int round_count "nullable"
        text win_rule
        text status
        long created_at_epoch_ms
    }
    session_categories {
        long id PK
        long session_id FK "CASCADE"
        int position
        text name
    }
    session_players {
        long id PK
        long session_id FK "CASCADE"
        int position
        text name
    }
    score_entries {
        long session_id FK "CASCADE"
        long player_id FK "CASCADE"
        long category_id FK "CASCADE"
        int round
        int value "nullable"
    }
    app_state {
        int id PK "always 1"
        long last_open_session_id "nullable, FK SET NULL"
    }
```

Notes:

- `score_entries` has primary key `(player_id, category_id, round)` and an index on `session_id`.
- Enums are stored as their `name` strings through `TypeConverter`s. Unknown values fail loudly on read instead of being dropped silently.
- `win_rule` is stored now with a single value, `HIGHEST_WINS`, so adding `LOWEST_WINS` later needs no schema migration.
- Saving an edited profile runs in one `@Transaction`: update the `profiles` row, delete its `profile_categories`, insert the new ordered list. Sessions reference `session_categories`, never `profile_categories`, so this cannot affect existing sessions (2.4).
- `PRAGMA foreign_keys` is on (Room default), so `ON DELETE CASCADE` removes a session's children (7.5) and `SET NULL` keeps sessions when their profile is deleted (2.7).
- Room `exportSchema = true` with the schema JSON checked in, so future migrations can be tested.
- The largest session is 12 × 30 × 20 = 7,200 `score_entries` rows, inserted in one transaction at session start. That takes well under a second on a modern device.

## Correctness Properties

*A property is a characteristic or behavior that should hold true across all valid executions of a system-essentially, a formal statement about what the system should do. Properties serve as the bridge between human-readable specifications and machine-verifiable correctness guarantees.*

Most properties target the pure `domain` package. Properties 15–17 use an in-memory Room database under Robolectric.

### Property 1: Profile validation matches the reference rules

For any `ProfileDraft`, `ProfileValidator.validate` reports:
- a name error exactly when the trimmed name has fewer than 1 or more than 50 code points
- a category-count error exactly when the category count is outside 1..30
- an EMPTY/TOO_LONG error at exactly those category indices whose trimmed name is outside 1..40 code points
- a DUPLICATE error at exactly those indices whose normalized name (trimmed, lowercased) occurs more than once
- a Round_Count error exactly when Round_Mode is ROUND_BASED and the Round_Count text is not an integer in 1..20

`isValid` is true exactly when none of these errors is present.

**Validates: Requirements 1.2, 1.3, 1.4, 1.5, 1.7, 1.10**

### Property 2: Invalid profiles are never persisted

For any `ProfileDraft`, saving through `ProfileFormViewModel` with a fake `ProfileRepository` calls `save` exactly when `ProfileValidator.validate(draft).isValid` is true. When it is false, the UI state exposes every error produced by the validator.

**Validates: Requirements 1.9, 1.10**

### Property 3: Category reordering is a reversible permutation

For any category list and any index `i` with `0 < i < size`, `moveUp(list, i)` returns a permutation of `list` with elements `i` and `i-1` swapped. `moveDown(moveUp(list, i), i - 1)` equals `list`. Moving the first element up or the last element down returns `list` unchanged.

**Validates: Requirements 1.6**

### Property 4: Edit-form draft round trip

For any valid `GameProfile` `p`, `ProfileDraftMapper.toProfile(ProfileDraftMapper.toDraft(p), p.id, p.categories.ids)` equals `p`, and `ProfileValidator.validate(toDraft(p)).isValid` is true.

**Validates: Requirements 2.2**

### Property 5: Player list validation matches the reference rules

For any list of player name strings, `PlayerListValidator.validate` reports:
- a count error exactly when the size is outside 1..12
- an EMPTY/TOO_LONG error at exactly those indices whose trimmed name is outside 1..30 code points
- a DUPLICATE error at exactly those indices whose normalized name occurs more than once

**Validates: Requirements 3.2, 3.3, 3.4**

### Property 6: New sessions snapshot the profile and contain a complete empty grid

For any valid `GameProfile` and any valid player name list, `SessionFactory.create` produces a session that:
- has the profile's name, its categories (names in the same order), and its Round_Mode, Round_Count, and win rule
- has the trimmed player names in input order
- has a `scores` key set equal to players × categories × `1..(roundCount ?: 1)`, with every value `null`

**Validates: Requirements 3.1, 3.5**

### Property 7: Score grid shows exactly the session's cells in order

For any `GameSession` and any round `r` in `session.rounds`:
- `ScoreGrid.cellsFor(session, r)` has one row per player in player order.
- Each row has one key per category in session category order, all with round `r`.
- The union of `cellsFor` over all rounds equals `session.scores.keys`.

**Validates: Requirements 4.1, 4.2, 4.5**

### Property 8: Accessibility labels name the player, category, and action

For any non-blank player name, category name, and optional round:
- `A11yLabels.cell` contains the player name and the category name, plus the round number when one is given.
- `A11yLabels.increment` and `A11yLabels.decrement` contain the player name, the category name, and distinct action words ("Increase" / "Decrease").

**Validates: Requirements 4.4, 5.7**

### Property 9: Score parsing accepts exactly the valid integers

For any integer `v` in −9999..9999, `ScoreInput.parse` of `v.toString()`, with optional surrounding whitespace, optional leading zeros, or a leading `+`, returns `Valid(v)`. For any integer outside that range, it returns `OutOfRange`. For any string that is not blank and does not match `^\s*[+-]?\d+\s*$`, it returns `NotInteger`.

**Validates: Requirements 5.1, 5.6**

### Property 10: Invalid typed input keeps the last valid value

For any `ScoreCellState` with a valid `storedValue` and any text whose parse result is `NotInteger` or `OutOfRange`, `ScoreCellState.onTextChanged` returns a state with the same `storedValue` and a non-null `error`. For any text that parses to `Valid(v)`, the new `storedValue` is `v` and `error` is null.

**Validates: Requirements 5.6**

### Property 11: Stepper moves by one and stays in range

For any `current` in `{null} ∪ −9999..9999`, with `base = current ?: 0`:
- `ScoreInput.increment(current)` equals `min(base + 1, 9999)`.
- `ScoreInput.decrement(current)` equals `max(base − 1, −9999)`.
- Both results are always within −9999..9999.

**Validates: Requirements 5.2, 5.3, 5.4, 5.5**

### Property 12: Stepper increment/decrement round trip

For any `v` in −9998..9998, `ScoreInput.decrement(ScoreInput.increment(v))` equals `v`, and `ScoreInput.increment(ScoreInput.decrement(v))` equals `v`.

**Validates: Requirements 5.8**

### Property 13: Profile list is alphabetically sorted

For any list of profile summaries, `Sorting.profilesByName` returns a permutation of the input in which every adjacent pair `(a, b)` satisfies `collator.compare(a.name, b.name) <= 0`.

**Validates: Requirements 2.1**

### Property 14: Session list is newest first

For any list of session summaries, `Sorting.sessionsNewestFirst` returns a permutation of the input in which every adjacent pair `(a, b)` satisfies `a.createdAt >= b.createdAt`.

**Validates: Requirements 7.1**

### Property 15: Profile store round trip with overwrite

For any non-empty sequence of valid `GameProfile`s saved to the same id, a later `ProfileRepository.get(id)` returns a profile equal to the last one saved. Its categories exactly match the last profile's categories, in the same order. Profiles saved under new ids also load back equal to what was saved.

**Validates: Requirements 2.3, 6.5**

### Property 16: Session store round trip

For any `GameSession`, including any mix of null and non-null score values, any status, and either Round_Mode, `SessionRepository.create` followed by any sequence of `setScore`/`setStatus` calls, and then `get`, returns a session equal to the in-memory model after applying the same operations.

**Validates: Requirements 3.5, 6.4**

### Property 17: Sessions are isolated from profile edits and deletion

For any profile `p`, session `s` created from `p`, and any valid edited profile `p'` with the same id:
- after `save(p')`, `SessionRepository.get(s.id)` equals `s`
- after `delete(p.id)`, `SessionRepository.get(s.id)` equals `s` with `sourceProfileId = null`

**Validates: Requirements 2.4, 2.7**

### Property 18: Totals and subtotals match the scores, and points are conserved

For any `GameSession`, `ScoreCalculator.calculate`:
- gives each player a `categorySubtotals[c]` equal to the sum over all rounds of that player's non-null entries for category `c`
- gives each player a `total` equal to the sum of that player's subtotals, with null counted as 0
- produces totals whose sum across all players equals the sum of all non-null values in `session.scores`

**Validates: Requirements 8.2, 8.6, 8.10**

### Property 19: Empty entry count is exact

For any `GameSession`, `ScoreCalculator.calculate(session).emptyEntryCount` equals the number of `null` values in `session.scores`. `ScoreEntryViewModel.onWhoWon` shows the empty-entry prompt exactly when that count is greater than 0.

**Validates: Requirements 8.3**

### Property 20: Ranking is ordered highest to lowest

For any `GameSession`, `calculate(session).ranked` is a permutation of `session.players`, and its totals are non-increasing.

**Validates: Requirements 8.5**

### Property 21: Winners are exactly the players with the highest total

For any `GameSession` with at least one player, `calculate(session).winners` is non-empty and equals the set of players whose total equals the maximum total. `isWinner` is true for exactly those players. Generators are biased toward tied totals.

**Validates: Requirements 8.7, 8.8**

### Property 22: Reordering players or categories does not change results

For any `GameSession` and any permutations of its `players` and `categories` lists, calculating on the reordered session yields the same total for each player id and the same `winners` set as calculating on the original.

**Validates: Requirements 8.11**

## Error Handling

| Situation | Handling | Req |
|---|---|---|
| Profile form invalid on save | Field-level `supportingText` errors with `isError = true`. Focus moves to the first invalid field, and a polite live region announces "Fix N errors to save". Nothing is written. | 1.5, 1.10 |
| Player list invalid on confirm | Same pattern. No session is created. | 3.2–3.4 |
| Typed score not an integer / out of range | Inline error under the cell. The stored value stays unchanged. Leaving the field with invalid text reverts the text to the stored value, and the error clears. | 5.6 |
| Stepper at boundary | The value clamps silently. The button stays enabled so the control layout stays stable. | 5.5 |
| `setScore` / `setStatus` / `create` throws (`SQLiteException`, disk full) | The ViewModel catches the exception and emits a `UiEvent.SaveFailed`. A `Snackbar` shows "Your latest change was not saved." with a Retry action that re-sends the same write. The UI keeps showing the value the user entered, so they can retry. The error is logged. | 6.6 |
| Profile save / delete throws | A snackbar says "Couldn't save the game profile." or "Couldn't delete …". The form stays open. | 1.9, 2.6 |
| Session or profile id from nav args no longer exists (deleted, stale back stack) | The screen shows "This game no longer exists" and returns to the list. | 7.x |
| `lastOpenSessionId` points to a missing or finished session at launch | The repository returns `null` and clears the marker. The app opens the session list. | 6.3 |
| Unknown enum string in the DB | Mapping throws. That signals a bug or bad migration, and the test suite catches it. It is never silently defaulted. | 6.2 |
| Database schema change in a future version | Room migrations are written explicitly, with no `fallbackToDestructiveMigration`. That would delete user data and break Req 6.2. | 6.2 |

## Testing Strategy

### Tooling

- **Unit and property tests (JVM, `src/test`)**: JUnit 4 + [Kotest property testing](https://kotest.io/docs/proptest/property-based-testing.html) (`io.kotest:kotest-property`) + Kotest assertions. `kotlinx-coroutines-test` for ViewModels, with fake repositories.
- **Room property and integration tests**: Robolectric with `Room.inMemoryDatabaseBuilder`, run as JVM tests. File-backed DB reopen tests go in `src/androidTest`.
- **UI tests (`src/androidTest`)**: Compose UI test (`createAndroidComposeRule`) with semantics matchers. The Android accessibility test framework checks are enabled through `enableAccessibilityChecks()` for touch target size and labels.
- Dependency versions are pinned exactly in `gradle/libs.versions.toml`.

### Property-based tests

- Each correctness property (1–22) is implemented by a single property-based test.
- Each property test runs at least 100 iterations: `checkAll(PropTestConfig(iterations = …), …)`. Pure-domain properties use the Kotest default of 1000. Room-backed properties (15–17) use 100 to keep runtime reasonable.
- Each test carries a tag comment in this format:
  `// Feature: board-game-score-tracker, Property 18: Totals and subtotals match the scores, and points are conserved`
- Shared generators live in `src/test/.../Generators.kt`:
  - `Arb.profileDraft()`: names drawn from boundary lengths (0, 1, 50, 51), whitespace padding, mixed case, emoji, and injected duplicates.
  - `Arb.validProfile()` and `Arb.gameSession()`: 1–12 players, 1–30 categories, either Round_Mode, and Round_Count 1–20. Scores mix `null`, 0, ±9999, and random values in range. A tie-biased mode copies one player's scores to another.
  - `Arb.scoreText()`: valid integers, out-of-range integers, very long digit strings, `"-"`, decimals, letters, and blanks.
- Failures print the Kotest seed, so any failure can be reproduced.

### Example-based unit tests

These cover behavior that properties do not:
- `increment(null) == 1`, `decrement(null) == -1`, `increment(9999) == 9999`, and `decrement(-9999) == -9999`. These are explicit regression anchors for 5.4 and 5.5.
- Who Won: status set to FINISHED, last-open marker cleared, navigation event emitted (8.4). "Edit scores" sets IN_PROGRESS and navigates back (8.9).
- `AppStateRepository.lastOpenSessionId` returns `null` for finished or deleted sessions (6.3).
- The ViewModel calls `setScore` immediately on commit with no debounce, and a failing fake repository produces `SaveFailed` (6.1, 6.6).
- Deleting a session removes all child rows (7.5). Deleting a profile removes only the profile and its categories (2.6).

### Integration tests (instrumented)

- Restart durability (6.2): write profiles and sessions to a file-backed DB, close it, reopen it, and assert equality. Two or three representative fixtures, including the largest one (12 × 30 × 20).
- Reopen on restart (6.3): open a session, kill the activity with `ActivityScenario.recreate()` and with a fresh launch after `close()`, and assert that ScoreEntry is shown.
- Persistence latency (6.1): time `setScore` on the largest session fixture and assert it stays below 1 second (it is expected to take milliseconds).

### UI tests (Compose)

- Profile form fields are present (1.1). Round_Count is hidden in single-tally mode (1.8). Error text appears next to invalid fields (1.10).
- Delete confirmations for profiles and sessions (2.5, 7.4). Tapping sessions routes to the right screen (7.2, 7.3).
- Score entry: every round shows with its "Round k of N" heading, and subtotal rows appear after every round except the last (4.3). No total text nodes are present (4.6). The Who Won button is present (8.1). The empty-entry dialog shows the count (8.3).
- Stepper buttons are at least 48dp and have content descriptions (5.7). Accessibility checks are enabled across all screens.
- Final screen: rows are in ranked order, subtotals are shown, and the winner/tie badge appears on the correct rows (8.5–8.8).

### Not automated

How the layout reads on small phones and with large font scales gets a manual check. Full WCAG conformance also needs manual testing with TalkBack and an accessibility review.
