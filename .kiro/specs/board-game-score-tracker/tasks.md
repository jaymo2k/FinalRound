# Implementation Plan: board-game-score-tracker

## Overview

The plan builds FinalRound from the bottom up. It starts with a Gradle Kotlin DSL Android project with pinned dependencies. Next comes the pure-Kotlin `domain` package and its property tests, then the Room persistence layer and repositories, then the ViewModels, and then the Compose screens. Navigation and resuming the open session come last. Each step uses only code from earlier steps, and the final steps wire everything into `MainActivity`. The language is Kotlin throughout, as in the design.

Package root: `com.finalround` (module `app`). JVM tests go in `app/src/test/java/com/finalround/...`. Instrumented tests go in `app/src/androidTest/java/com/finalround/...`.

## Tasks

- [x] 1. Scaffold the Android project with pinned dependencies
  - Create `settings.gradle.kts`, root `build.gradle.kts`, `gradle.properties`, the Gradle wrapper, and the `app` module `build.gradle.kts` (Kotlin DSL)
  - Create `gradle/libs.versions.toml` with exact pinned versions for: Android Gradle Plugin, Kotlin, KSP, Compose BOM, Material 3, Activity Compose, Lifecycle ViewModel Compose, Navigation Compose, kotlinx-serialization, Room (runtime, ktx, compiler, testing), kotlinx-coroutines (android, test), JUnit 4, `io.kotest:kotest-property`, `io.kotest:kotest-assertions-core`, Robolectric, AndroidX Test (core, ext-junit, runner), Compose UI test (`ui-test-junit4`, `ui-test-manifest`), and the accessibility test framework
  - Configure the `app` module: Compose enabled, KSP for the Room compiler, Room `exportSchema = true` with schema directory `app/schemas` checked in, kotlinx-serialization plugin, `testOptions.unitTests.isIncludeAndroidResources = true` for Robolectric
  - Add `AndroidManifest.xml`, an empty `MainActivity` with a Material 3 theme, and the package skeleton `domain`, `data`, `ui`, `di`
  - Add a trivial JUnit 4 + Kotest `checkAll` smoke test so the test setup is proven to work
  - Extend `.gitignore` for Gradle and Android build outputs
  - _Requirements: 6.2 (foundation for all requirements)_

- [x] 2. Domain models and shared test generators
  - [x] 2.1 Create domain models and shared name rules
    - `domain/Models.kt`: `ProfileId`, `SessionId`, `CategoryId`, `PlayerId` value classes; `RoundMode`, `SessionStatus`; `ScoringCategory`, `GameProfile`, `ProfileDraft`, `Player`, `ScoreKey`, `GameSession` (with `rounds`), `NewSession`, `ProfileSummary`, `SessionSummary`
    - `domain/WinRule.kt`: `WinRule.HIGHEST_WINS` with `totalComparator`
    - `domain/NameRules.kt`: `normalize(s) = s.trim().lowercase(Locale.ROOT)` and a code-point length helper
    - _Requirements: 1.2, 1.4, 1.5, 3.3, 3.4, 8.7_

  - [x] 2.2 Create shared Kotest generators
    - `src/test/.../Generators.kt`: `Arb.profileDraft()` (boundary lengths 0/1/50/51, whitespace padding, mixed case, emoji, injected duplicates), `Arb.validProfile()`, `Arb.playerNames()`, `Arb.gameSession()` (1–12 players, 1–30 categories, either Round_Mode, Round_Count 1–20, scores mixing null/0/±9999/random, tie-biased mode), `Arb.scoreText()`
    - _Requirements: 1.2–1.7, 3.2–3.4, 5.1, 5.6, 8.7, 8.8_

- [x] 3. Profile and player validation, reordering, and draft mapping
  - [x] 3.1 Implement `ProfileValidator`
    - `domain/ProfileValidator.kt` with `ProfileValidationResult` and error enums (`NameError`, `CountError`, `CategoryError`, `RoundCountError`)
    - Trim names, count code points, mark every member of a duplicate group, and check Round_Count only for `ROUND_BASED`
    - _Requirements: 1.2, 1.3, 1.4, 1.5, 1.7, 1.10_

  - [x] 3.2 Write property test for `ProfileValidator`
    - File: `ProfileValidatorPropertyTest.kt`
    - **Property 1: Profile validation matches the reference rules**
    - **Validates: Requirements 1.2, 1.3, 1.4, 1.5, 1.7, 1.10**

  - [x] 3.3 Implement `PlayerListValidator`
    - `domain/PlayerListValidator.kt` with count error and per-index EMPTY/TOO_LONG/DUPLICATE, using `NameRules`
    - _Requirements: 3.2, 3.3, 3.4_

  - [x] 3.4 Write property test for `PlayerListValidator`
    - File: `PlayerListValidatorPropertyTest.kt`
    - **Property 5: Player list validation matches the reference rules**
    - **Validates: Requirements 3.2, 3.3, 3.4**

  - [x] 3.5 Implement `CategoryOrdering` and `ProfileDraftMapper`
    - `domain/CategoryOrdering.kt`: `moveUp(list, index)`, `moveDown(list, index)`, with no-op at the edges
    - `domain/ProfileDraftMapper.kt`: `toDraft(profile)` and `toProfile(draft, id, existingCategoryIds)` (trims names, parses Round_Count, `null` for single-tally)
    - _Requirements: 1.6, 2.2_

  - [x] 3.6 Write property test for category reordering
    - File: `CategoryOrderingPropertyTest.kt`
    - **Property 3: Category reordering is a reversible permutation**
    - **Validates: Requirements 1.6**

  - [x] 3.7 Write property test for draft round trip
    - File: `ProfileDraftMapperPropertyTest.kt`
    - **Property 4: Edit-form draft round trip**
    - **Validates: Requirements 2.2**

- [x] 4. Score input parsing, Stepper arithmetic, and cell state
  - [x] 4.1 Implement `ScoreInput`
    - `domain/ScoreInput.kt`: `parse` (trim, blank → `Valid(null)`, regex `^[+-]?\d+$`, more than 4 significant digits → `OutOfRange` before conversion), `increment`, `decrement` with clamping to −9999..9999
    - _Requirements: 5.1, 5.2, 5.3, 5.4, 5.5, 5.6_

  - [x] 4.2 Write property test for score parsing
    - File: `ScoreInputParsePropertyTest.kt`
    - **Property 9: Score parsing accepts exactly the valid integers**
    - **Validates: Requirements 5.1, 5.6**

  - [x] 4.3 Write property test for Stepper range
    - File: `ScoreInputStepperPropertyTest.kt`
    - **Property 11: Stepper moves by one and stays in range**
    - **Validates: Requirements 5.2, 5.3, 5.4, 5.5**

  - [x] 4.4 Write property test for Stepper round trip
    - File: `ScoreInputRoundTripPropertyTest.kt`
    - **Property 12: Stepper increment/decrement round trip**
    - **Validates: Requirements 5.8**

  - [x] 4.5 Write unit tests for Stepper boundary anchors
    - File: `ScoreInputTest.kt`: `increment(null) == 1`, `decrement(null) == -1`, `increment(9999) == 9999`, `decrement(-9999) == -9999`, `parse("-")` is `NotInteger`, a 30-digit string is `OutOfRange`
    - _Requirements: 5.4, 5.5, 5.6_

  - [x] 4.6 Implement `ScoreCellState` reducer
    - `domain/ScoreCellState.kt`: `ScoreCellState(text, storedValue, error)` and pure `onTextChanged(state, text)`; also `onStepped(state, newValue)` and `onFocusLost(state)` (reverts invalid text to the stored value and clears the error)
    - _Requirements: 5.6_

  - [x] 4.7 Write property test for `ScoreCellState`
    - File: `ScoreCellStatePropertyTest.kt`
    - **Property 10: Invalid typed input keeps the last valid value**
    - **Validates: Requirements 5.6**

- [x] 5. Session creation, grid model, calculation, and sorting
  - [x] 5.1 Implement `SessionFactory`
    - `domain/SessionFactory.kt`: snapshot name, ordered categories, Round_Mode, Round_Count, win rule; trim player names; build a `null` Score_Entry for every player × category × `1..(roundCount ?: 1)`
    - _Requirements: 3.1, 3.5_

  - [x] 5.2 Write property test for `SessionFactory`
    - File: `SessionFactoryPropertyTest.kt`
    - **Property 6: New sessions snapshot the profile and contain a complete empty grid**
    - **Validates: Requirements 3.1, 3.5**

  - [x] 5.3 Implement `ScoreGrid` and `A11yLabels`
    - `domain/ScoreGrid.kt`: `cellsFor(session, round)` with rows in player order and columns in session category order
    - `domain/A11yLabels.kt`: `cell(player, category, round?)` ("Score for {player}, {category}[, round {k}]"), `increment(...)` ("Increase {player} {category} by 1"), `decrement(...)` ("Decrease {player} {category} by 1")
    - _Requirements: 4.1, 4.2, 4.4, 4.5, 5.7_

  - [x] 5.4 Write property test for `ScoreGrid`
    - File: `ScoreGridPropertyTest.kt`
    - **Property 7: Score grid shows exactly the session's cells in order**
    - **Validates: Requirements 4.1, 4.2, 4.5**

  - [x] 5.5 Write property test for `A11yLabels`
    - File: `A11yLabelsPropertyTest.kt`
    - **Property 8: Accessibility labels name the player, category, and action**
    - **Validates: Requirements 4.4, 5.7**

  - [x] 5.6 Implement `ScoreCalculator`
    - `domain/ScoreCalculator.kt`: `PlayerResult`, `SessionResult`, `calculate(session)` with per-category subtotals, totals (null = 0), ranking by `winRule.totalComparator` then player position, winners as all players with the best total, and `emptyEntryCount`
    - _Requirements: 8.2, 8.3, 8.5, 8.6, 8.7, 8.8, 8.10, 8.11_

  - [x] 5.7 Write property test for totals and conservation
    - File: `ScoreCalculatorTotalsPropertyTest.kt`
    - **Property 18: Totals and subtotals match the scores, and points are conserved**
    - **Validates: Requirements 8.2, 8.6, 8.10**

  - [x] 5.8 Write property test for ranking order
    - File: `ScoreCalculatorRankingPropertyTest.kt`
    - **Property 20: Ranking is ordered highest to lowest**
    - **Validates: Requirements 8.5**

  - [x] 5.9 Write property test for winners
    - File: `ScoreCalculatorWinnersPropertyTest.kt`, using the tie-biased generator
    - **Property 21: Winners are exactly the players with the highest total**
    - **Validates: Requirements 8.7, 8.8**

  - [x] 5.10 Write property test for reordering invariance
    - File: `ScoreCalculatorConfluencePropertyTest.kt`
    - **Property 22: Reordering players or categories does not change results**
    - **Validates: Requirements 8.11**

  - [x] 5.11 Implement `Sorting`
    - `domain/Sorting.kt`: `profilesByName(profiles, collator)` (ties by id) and `sessionsNewestFirst(sessions)` (ties by id descending)
    - _Requirements: 2.1, 7.1_

  - [x] 5.12 Write property test for profile sorting
    - File: `SortingProfilesPropertyTest.kt`
    - **Property 13: Profile list is alphabetically sorted**
    - **Validates: Requirements 2.1**

  - [x] 5.13 Write property test for session sorting
    - File: `SortingSessionsPropertyTest.kt`
    - **Property 14: Session list is newest first**
    - **Validates: Requirements 7.1**

- [x] 6. Checkpoint - Domain layer complete
  - Ensure all tests pass, ask the user if questions arise.

- [x] 7. Room persistence layer and repositories
  - [x] 7.1 Create Room entities, type converters, DAOs, and database
    - `data/db/`: entities `profiles`, `profile_categories`, `sessions`, `session_categories`, `session_players`, `score_entries` (PK `(player_id, category_id, round)`, index on `session_id`), `app_state` (single row id 1), with the foreign keys from the design (CASCADE for children, SET NULL for `source_profile_id` and `last_open_session_id`)
    - Enum `TypeConverter`s that store `name` and throw on unknown values
    - DAOs `ProfileDao`, `SessionDao`, `AppStateDao`; `FinalRoundDatabase` with `exportSchema = true` and no destructive migration fallback
    - _Requirements: 2.6, 2.7, 6.2, 7.5_

  - [x] 7.2 Implement entity ↔ domain mappers
    - `data/mapper/`: map profiles with ordered categories, sessions with ordered categories/players and the full score map, and summaries for list screens
    - _Requirements: 6.4, 6.5_

  - [x] 7.3 Implement `ProfileRepository` (Profile_Store)
    - `data/ProfileRepository.kt` interface and `RoomProfileRepository`: `observeProfiles`, `get`, `save` (one `@Transaction`: upsert profile, delete and reinsert ordered categories), `delete`
    - _Requirements: 1.9, 2.3, 2.4, 2.6, 2.7, 6.5_

  - [x] 7.4 Implement `SessionRepository` (Session_Store)
    - `data/SessionRepository.kt` interface and `RoomSessionRepository`: `observeSessions`, `observeSession`, `get`, `create` (session + categories + players + all empty entries in one transaction), `setScore` (single-row UPDATE), `setStatus`, `delete`
    - _Requirements: 3.5, 6.1, 6.4, 7.5, 8.4, 8.9_

  - [x] 7.5 Implement `AppStateRepository`
    - `data/AppStateRepository.kt` interface and `RoomAppStateRepository`: `lastOpenSessionId()` returns the id only if the session exists and is `IN_PROGRESS`, and otherwise clears the marker and returns null; `setLastOpenSession(id?)`
    - _Requirements: 6.3_

  - [x] 7.6 Write property test for the profile store round trip
    - File: `ProfileRepositoryPropertyTest.kt` (Robolectric, in-memory Room, 100 iterations)
    - **Property 15: Profile store round trip with overwrite**
    - **Validates: Requirements 2.3, 6.5**

  - [x] 7.7 Write property test for the session store round trip
    - File: `SessionRepositoryPropertyTest.kt` (Robolectric, in-memory Room, 100 iterations)
    - **Property 16: Session store round trip**
    - **Validates: Requirements 3.5, 6.4**

  - [x] 7.8 Write property test for session isolation from profile changes
    - File: `SessionIsolationPropertyTest.kt` (Robolectric, in-memory Room, 100 iterations)
    - **Property 17: Sessions are isolated from profile edits and deletion**
    - **Validates: Requirements 2.4, 2.7**

  - [x] 7.9 Write unit tests for deletion and app state
    - File: `RepositoryBehaviorTest.kt`: deleting a session removes all child rows; deleting a profile removes only the profile and its categories; `lastOpenSessionId` returns null for finished or deleted sessions
    - _Requirements: 2.6, 6.3, 7.5_

  - [x] 7.10 Create manual DI `AppContainer`
    - `di/AppContainer.kt` building `FinalRoundDatabase` and the three repositories; `FinalRoundApplication` that holds the container, registered in the manifest
    - _Requirements: 6.2_

- [x] 8. Checkpoint - Persistence layer complete
  - Ensure all tests pass, ask the user if questions arise.

- [x] 9. ViewModels
  - [x] 9.1 Create shared ViewModel infrastructure and test fakes
    - `ui/common/UiEvent.kt` (`SaveFailed(retry)`, `ShowMessage`, `Navigate`), and a `ViewModelProvider.Factory` helper that reads `AppContainer`
    - `src/test/.../fakes/`: in-memory `FakeProfileRepository`, `FakeSessionRepository` (with a switch to throw on writes), `FakeAppStateRepository`
    - _Requirements: 6.6_

  - [x] 9.2 Implement `ProfileListViewModel`
    - Sorted profiles via `Sorting.profilesByName`, delete-confirmation state (request → confirm/cancel), delete error event
    - _Requirements: 2.1, 2.5, 2.6_

  - [x] 9.3 Implement `ProfileFormViewModel`
    - `ProfileDraft` in `SavedStateHandle`; load and pre-fill via `ProfileDraftMapper.toDraft` when editing; field edit events, category add/remove/move up/move down via `CategoryOrdering`; on save run `ProfileValidator`, expose errors and the error count, call `save` only when valid, emit a save-failed event on exception
    - _Requirements: 1.1–1.10, 2.2, 2.3_

  - [x] 9.4 Write property test for invalid profiles not persisted
    - File: `ProfileFormViewModelPropertyTest.kt`
    - **Property 2: Invalid profiles are never persisted**
    - **Validates: Requirements 1.9, 1.10**

  - [x] 9.5 Implement `NewSessionViewModel`
    - Player name list (add/remove, 1–12) in `SavedStateHandle`; on confirm run `PlayerListValidator`, then `SessionFactory.create` and `SessionRepository.create`, then emit navigation to `ScoreEntry(sessionId)`; error event on failure
    - _Requirements: 3.1–3.6_

  - [x] 9.6 Write unit tests for `NewSessionViewModel`
    - File: `NewSessionViewModelTest.kt`: invalid list creates no session; valid list creates the session and emits navigation; repository failure emits an error
    - _Requirements: 3.2, 3.4, 3.5, 3.6_

  - [x] 9.7 Implement `ScoreEntryViewModel`
    - Observe the session; selected round in `SavedStateHandle`; mark the session as last open on init; `onValueCommitted` calls `setScore` immediately with per-cell serialization (Mutex/conflated channel); `SaveFailed` with retry on exception; `onWhoWon` shows the empty-entry dialog with the count when `emptyEntryCount > 0`, and otherwise (or on Continue) sets FINISHED, clears last open, and navigates to `FinalScore`; `onBack` clears last open
    - _Requirements: 4.1–4.6, 5.2–5.6, 6.1, 6.3, 6.6, 8.1–8.4_

  - [x] 9.8 Write property test for the empty entry count prompt
    - File: `EmptyEntryCountPropertyTest.kt` (covers both `ScoreCalculator.emptyEntryCount` and the `onWhoWon` prompt decision)
    - **Property 19: Empty entry count is exact**
    - **Validates: Requirements 8.3**

  - [x] 9.9 Write unit tests for `ScoreEntryViewModel`
    - File: `ScoreEntryViewModelTest.kt`: `setScore` is called immediately on commit; a failing fake produces `SaveFailed` and retry re-sends the write; Who Won sets FINISHED, clears last open, and emits navigation; Back clears last open
    - _Requirements: 6.1, 6.3, 6.6, 8.4_

  - [x] 9.10 Implement `FinalScoreViewModel`
    - Recalculate with `ScoreCalculator` from the observed session; "Edit scores" sets IN_PROGRESS, sets last open, and navigates to `ScoreEntry` popping `FinalScore`; missing session emits "This game no longer exists"
    - _Requirements: 8.5–8.9_

  - [x] 9.11 Write unit tests for `FinalScoreViewModel`
    - File: `FinalScoreViewModelTest.kt`: Edit scores sets IN_PROGRESS and last open, then navigates; missing session emits the not-found event
    - _Requirements: 8.9_

  - [x] 9.12 Implement `SessionListViewModel`
    - Sessions via `Sorting.sessionsNewestFirst`; tap routes to `ScoreEntry` for in-progress and `FinalScore` for finished; delete-confirmation state; on confirmed delete, also clear last open if it matches
    - _Requirements: 7.1–7.5_

  - [x] 9.13 Write unit tests for list ViewModels
    - File: `ListViewModelsTest.kt`: delete happens only after confirm for profiles and sessions; session tap routing by status
    - _Requirements: 2.5, 2.6, 7.2, 7.3, 7.4, 7.5_

- [x] 10. Checkpoint - ViewModels complete
  - Ensure all tests pass, ask the user if questions arise.

- [x] 11. Compose screens
  - [x] 11.1 Implement `ProfileListScreen`
    - Stateless screen: profile list with create, edit, start session, and delete actions; delete confirmation `AlertDialog`; snackbar for errors
    - _Requirements: 2.1, 2.5, 2.6_

  - [x] 11.2 Implement `ProfileFormScreen`
    - Name field, category rows with Move up/Move down icon buttons (content descriptions such as "Move {category} up"), add/remove category, Round_Mode segmented button, Round_Count field shown only for round-based; `supportingText` errors with `isError`; focus the first invalid field and announce "Fix N errors to save" in a polite live region
    - _Requirements: 1.1, 1.5, 1.6, 1.7, 1.8, 1.10, 2.2_

  - [x] 11.3 Implement `NewSessionScreen`
    - Player name fields with add/remove (1–12), inline errors, confirm button
    - _Requirements: 3.2, 3.3, 3.4, 3.6_

  - [x] 11.4 Implement `ScoreCell` composable
    - `KeyboardType.Number` field driven by `ScoreCellState`; inline error "Whole number from −9999 to 9999"; revert on focus loss; −/+ `IconButton`s with `minimumInteractiveComponentSize()` and `A11yLabels` content descriptions; field content description from `A11yLabels.cell`
    - _Requirements: 4.4, 5.1–5.7_

  - [x] 11.5 Implement `ScoreEntryScreen`
    - Player rows × category columns with a sticky player name, horizontal and vertical scrolling, rendering `ScoreGrid.cellsFor`; `ScrollableTabRow` "Round 1…N" and a "Round k of N" heading for round-based sessions; no totals; bottom bar "Who Won" button; empty-entry dialog "N scores are empty. Empty scores count as 0." with Continue / Back to scores; snackbar "Your latest change was not saved." with Retry
    - _Requirements: 4.1–4.6, 6.6, 8.1, 8.3_

  - [x] 11.6 Implement `FinalScoreScreen`
    - Ranked player rows with totals, per-category subtotals, Winner / Tied winner badges (text, not color alone), "Edit scores" action
    - _Requirements: 8.5, 8.6, 8.7, 8.8, 8.9_

  - [x] 11.7 Implement `SessionListScreen`
    - Session rows with game name, player names, creation date, and an in-progress/finished status chip; tap routing; delete confirmation dialog; entry point to the profile list
    - _Requirements: 7.1–7.5_

  - [x] 11.8 Write Compose UI tests for screens
    - `src/androidTest/.../ui/`: profile form fields present (1.1), Round_Count hidden in single-tally (1.8), error text next to invalid fields (1.10); delete confirmations (2.5, 7.4); Round tab switches the round and label (4.3); no total text nodes on score entry (4.6); Who Won present (8.1); empty-entry dialog shows the count (8.3); Stepper buttons ≥ 48dp with content descriptions (5.7); final screen order, subtotals, and winner/tie badges (8.5–8.8); `enableAccessibilityChecks()` on all tests
    - _Requirements: 1.1, 1.8, 1.10, 2.5, 4.3, 4.6, 5.7, 7.4, 8.1, 8.3, 8.5–8.8_

- [x] 12. Navigation and resuming the open session
  - [x] 12.1 Implement routes and `NavHost`
    - `ui/nav/Routes.kt` with `@Serializable` `SessionList`, `ProfileList`, `ProfileForm(profileId: Long?)`, `NewSession(profileId: Long)`, `ScoreEntry(sessionId: Long)`, `FinalScore(sessionId: Long)`; `FinalRoundNavHost` wiring every screen to its ViewModel and handling navigation events (including popping `FinalScore` on Edit scores)
    - Set `FinalRoundNavHost` as the content of `MainActivity`
    - _Requirements: 3.6, 7.2, 7.3, 8.4, 8.9_

  - [x] 12.2 Implement resume on launch
    - In `MainActivity`, on a fresh launch (no saved instance state), read `AppStateRepository.lastOpenSessionId()` once; if it returns an id, push `ScoreEntry(sessionId)` on top of `SessionList`
    - _Requirements: 6.3_

  - [x] 12.3 Write instrumented integration tests for durability
    - `src/androidTest/.../integration/`: file-backed DB close/reopen equality for representative fixtures including 12 × 30 × 20 (6.2); reopen on restart via `ActivityScenario.recreate()` and a fresh launch after `close()` (6.3); `setScore` on the largest fixture completes in under 1 second (6.1)
    - _Requirements: 6.1, 6.2, 6.3_

  - [x] 12.4 Write navigation UI tests
    - `src/androidTest/.../ui/NavigationTest.kt`: in-progress session opens Score_Entry_Screen, finished session opens Final_Score_Screen, new session confirm lands on Score_Entry_Screen, Edit scores returns to Score_Entry_Screen
    - _Requirements: 3.6, 7.2, 7.3, 8.9_

- [x] 13. Final checkpoint - Ensure all tests pass
  - Ensure all tests pass, ask the user if questions arise.

## Notes

- Tasks marked with `*` are optional and can be skipped for a faster MVP. Task 2.2 (generators) is required by every property test.
- Each property test carries the tag comment `// Feature: board-game-score-tracker, Property N: <title>`. Pure-domain properties run 1000 iterations and Room-backed properties (15–17) run 100.
- Each property test lives in its own file, so tests in the same wave do not edit the same file.
- Instrumented tests (11.8, 12.3, 12.4) need an emulator or device.
- Layout checks on small phones and large font scales, and a full WCAG review with TalkBack, still have to be done by hand. They are not part of this task list.

## Task Dependency Graph

```json
{
  "waves": [
    { "id": 0, "tasks": ["1"] },
    { "id": 1, "tasks": ["2.1"] },
    { "id": 2, "tasks": ["2.2", "3.1", "3.3", "3.5", "4.1", "5.1", "5.3", "5.6", "5.11"] },
    { "id": 3, "tasks": ["3.2", "3.4", "3.6", "3.7", "4.2", "4.3", "4.4", "4.5", "4.6", "5.2", "5.4", "5.5", "5.7", "5.8", "5.9", "5.10", "5.12", "5.13"] },
    { "id": 4, "tasks": ["4.7"] },
    { "id": 5, "tasks": ["6"] },
    { "id": 6, "tasks": ["7.1"] },
    { "id": 7, "tasks": ["7.2"] },
    { "id": 8, "tasks": ["7.3", "7.4", "7.5"] },
    { "id": 9, "tasks": ["7.6", "7.7", "7.8", "7.9", "7.10"] },
    { "id": 10, "tasks": ["8"] },
    { "id": 11, "tasks": ["9.1"] },
    { "id": 12, "tasks": ["9.2", "9.3", "9.5", "9.7", "9.10", "9.12"] },
    { "id": 13, "tasks": ["9.4", "9.6", "9.8", "9.9", "9.11", "9.13"] },
    { "id": 14, "tasks": ["10"] },
    { "id": 15, "tasks": ["11.1", "11.2", "11.3", "11.4", "11.6", "11.7"] },
    { "id": 16, "tasks": ["11.5"] },
    { "id": 17, "tasks": ["12.1"] },
    { "id": 18, "tasks": ["12.2"] },
    { "id": 19, "tasks": ["11.8", "12.3", "12.4"] },
    { "id": 20, "tasks": ["13"] }
  ]
}
```
