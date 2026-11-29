# Requirements Document

## Introduction

FinalRound is a simple Android app for tracking scores while playing board games. Users define a Game_Profile for a board game, listing its Scoring_Categories (for example "Green Card points") and whether scoring happens over a fixed number of Rounds. Users then start a Game_Session from a Game_Profile, add Players, and enter scores per Player per Scoring_Category (and per Round, for round-based games) using a numeric input with a +1/−1 Stepper. Totals are hidden during entry. When the user presses "Who Won", the app calculates totals and shows them on a Final_Score_Screen. Game_Profiles and Game_Sessions are stored on the device and survive app restarts and process death.

## Glossary

- **App**: The FinalRound Android application as a whole.
- **Game_Profile**: A reusable template for a board game, consisting of a name, an ordered list of Scoring_Categories, a Round_Mode flag, and (when round-based) a Round_Count.
- **Scoring_Category**: A named source of points within a Game_Profile (for example "Green Card points").
- **Round_Mode**: A Game_Profile setting that is either "round-based" (scores are entered per Round) or "single-tally" (one score per Player per Scoring_Category).
- **Round**: One numbered scoring phase of a round-based game, numbered 1 to Round_Count.
- **Round_Count**: The number of Rounds in a round-based Game_Profile; an integer from 1 to 20.
- **Game_Session**: One play-through of a game, created from a Game_Profile, containing a list of Players and their Score_Entries.
- **Player**: A named participant in a Game_Session.
- **Score_Entry**: The integer score for one Player in one Scoring_Category (and, for round-based sessions, one Round).
- **Score_Cell**: The UI control for one Score_Entry, consisting of a numeric input field and a Stepper.
- **Stepper**: A rocker-style control attached to a Score_Cell with an increment (+1) and a decrement (−1) action.
- **Score_Entry_Screen**: The screen where users enter Score_Entries for a Game_Session.
- **Final_Score_Screen**: The screen that displays calculated totals and the winner(s) of a Game_Session.
- **Player_Total**: The sum of all Score_Entries for one Player in a Game_Session.
- **Win_Rule**: A Game_Profile setting, shown as "Winner is…" with the options "Highest score" (default) and "Lowest score". Each Game_Session copies its profile's Win_Rule when it is created.
- **Best_Total**: The highest Player_Total in a Game_Session whose Win_Rule is "Highest score", or the lowest Player_Total when it is "Lowest score".
- **Winner**: The Player or Players whose Player_Total equals the Best_Total in the Game_Session.
- **Profile_Store**: The on-device persistent storage component for Game_Profiles.
- **Session_Store**: The on-device persistent storage component for Game_Sessions.
- **Score_Calculator**: The component that computes Player_Totals and Winners from a Game_Session.

## Requirements

### Requirement 1: Create a Game Profile

**User Story:** As a board game player, I want to create a profile for a board game with its scoring categories and round structure, so that I can reuse it every time I play that game.

#### Acceptance Criteria

1. WHEN the user chooses to create a Game_Profile, THE App SHALL display a form with fields for name, Scoring_Categories, Round_Mode, Round_Count, and a "Winner is…" Win_Rule selector ("Highest score" / "Lowest score", default "Highest score").
2. THE App SHALL require a Game_Profile name of 1 to 50 characters after trimming leading and trailing whitespace.
3. THE App SHALL require at least 1 and at most 30 Scoring_Categories per Game_Profile.
4. THE App SHALL require each Scoring_Category name to be 1 to 40 characters after trimming leading and trailing whitespace.
5. IF the user enters a Scoring_Category name that matches another Scoring_Category name in the same Game_Profile (case-insensitive, after trimming), THEN THE App SHALL display a duplicate-name error on that Scoring_Category and keep the Game_Profile unsaved.
6. THE App SHALL let the user reorder Scoring_Categories within the Game_Profile form.
7. WHILE Round_Mode is set to "round-based", THE App SHALL require a Round_Count between 1 and 20, entered using only ASCII digits 0-9.
8. WHILE Round_Mode is set to "single-tally", THE App SHALL hide the Round_Count field.
9. WHEN the user saves a Game_Profile form that passes all validation rules, THE Profile_Store SHALL persist the Game_Profile.
10. IF the user saves a Game_Profile form that fails a validation rule, THEN THE App SHALL display an error message next to each invalid field and keep the Game_Profile unsaved.

### Requirement 2: Manage Game Profiles

**User Story:** As a board game player, I want to view, edit, and delete my game profiles, so that I can keep my game library accurate.

#### Acceptance Criteria

1. THE App SHALL display a list of all saved Game_Profiles sorted alphabetically by name.
2. WHEN the user selects a Game_Profile to edit, THE App SHALL display the Game_Profile form pre-filled with the saved values.
3. WHEN the user saves an edited Game_Profile that passes all validation rules, THE Profile_Store SHALL replace the stored Game_Profile with the edited values.
4. WHEN a Game_Profile is edited, THE App SHALL keep the Scoring_Categories, Round_Mode, Round_Count, and Win_Rule of existing Game_Sessions unchanged.
5. WHEN the user requests deletion of a Game_Profile, THE App SHALL display a confirmation prompt before deleting.
6. WHEN the user confirms deletion of a Game_Profile, THE Profile_Store SHALL remove the Game_Profile.
7. WHEN a Game_Profile is deleted, THE Session_Store SHALL retain all existing Game_Sessions created from that Game_Profile.

### Requirement 3: Start a Game Session

**User Story:** As a board game player, I want to start a game from a profile and add the players, so that I can track scores for that play-through.

#### Acceptance Criteria

1. WHEN the user starts a new Game_Session from a Game_Profile, THE App SHALL copy the Game_Profile's name, Scoring_Categories, Round_Mode, Round_Count, and Win_Rule into the new Game_Session.
2. THE App SHALL require at least 1 and at most 12 Players per Game_Session.
3. THE App SHALL require each Player name to be 1 to 30 characters after trimming leading and trailing whitespace.
4. IF the user enters a Player name that matches another Player name in the same Game_Session (case-insensitive, after trimming), THEN THE App SHALL display a duplicate-name error and keep the Game_Session unstarted.
5. WHEN the user confirms the Player list, THE Session_Store SHALL persist the Game_Session with a creation timestamp and an empty Score_Entry for every Player and Scoring_Category combination (and every Round, for round-based sessions).
6. WHEN the Game_Session is persisted, THE App SHALL navigate to the Score_Entry_Screen for that Game_Session.

### Requirement 4: Score Entry Layout

**User Story:** As a board game player, I want a clear grid to enter each player's score per category and round, so that I can record scores as we play.

#### Acceptance Criteria

1. WHILE a Game_Session is in "single-tally" Round_Mode, THE Score_Entry_Screen SHALL display one Score_Cell per Player per Scoring_Category.
2. WHILE a Game_Session is in "round-based" Round_Mode, THE Score_Entry_Screen SHALL display one Score_Cell per Player per Scoring_Category per Round.
3. WHILE a Game_Session is in "round-based" Round_Mode, THE Score_Entry_Screen SHALL show every Round on one screen in Round order, SHALL label each Round with its number, and SHALL show each Player's running total through that Round after every Round except the last.
4. THE Score_Entry_Screen SHALL label every Score_Cell with the Player name and Scoring_Category name, including for screen readers.
5. THE Score_Entry_Screen SHALL display Scoring_Categories in the order defined in the Game_Session.
6. WHILE the user is entering scores, THE Score_Entry_Screen SHALL hide Player_Totals.

### Requirement 5: Score Cell Input and Stepper

**User Story:** As a board game player, I want to type a score or nudge it up and down by one, so that I can enter and adjust scores quickly during play.

#### Acceptance Criteria

1. THE Score_Cell SHALL accept integer values from −9999 to 9999 entered through a numeric keyboard.
2. WHEN the user activates the Stepper increment action, THE Score_Cell SHALL increase the Score_Entry value by 1.
3. WHEN the user activates the Stepper decrement action, THE Score_Cell SHALL decrease the Score_Entry value by 1.
4. WHEN the user activates a Stepper action on an empty Score_Cell, THE Score_Cell SHALL treat the starting value as 0 before applying the change.
5. IF a Stepper action would move the Score_Entry value outside the range −9999 to 9999, THEN THE Score_Cell SHALL keep the value at the range boundary.
6. IF the user types a value that is not an integer or is outside the range −9999 to 9999, THEN THE Score_Cell SHALL display an inline error and keep the last valid Score_Entry value stored.
7. THE Stepper SHALL provide increment and decrement touch targets of at least 48dp by 48dp, each with an accessible label naming the action, Player, and Scoring_Category.
8. FOR ALL valid Score_Entry values v within −9998 to 9998, applying one Stepper increment followed by one Stepper decrement SHALL produce v (round-trip property).

### Requirement 6: Durable Session Storage

**User Story:** As a board game player, I want my in-progress and finished games to be saved automatically, so that I do not lose scores if the app closes or my phone restarts.

#### Acceptance Criteria

1. WHEN a Score_Entry value changes, THE Session_Store SHALL persist the new value within 1 second.
2. WHEN the App restarts after being closed or terminated by the operating system, THE App SHALL restore every persisted Game_Profile and Game_Session with all Score_Entry values intact.
3. WHEN the App restarts while a Game_Session was open on the Score_Entry_Screen, THE App SHALL reopen that Game_Session on the Score_Entry_Screen.
4. FOR ALL Game_Sessions, saving to the Session_Store and then loading from the Session_Store SHALL produce an equivalent Game_Session (round-trip property).
5. FOR ALL Game_Profiles, saving to the Profile_Store and then loading from the Profile_Store SHALL produce an equivalent Game_Profile (round-trip property).
6. IF the Session_Store fails to persist a change, THEN THE App SHALL display an error message stating that the latest change was not saved.

### Requirement 7: Manage Game Sessions

**User Story:** As a board game player, I want to see my past and in-progress games, so that I can resume a game or review results.

#### Acceptance Criteria

1. THE App SHALL display a list of all Game_Sessions sorted by creation timestamp, newest first, showing the game name, Player names, creation date, and whether the Game_Session is in progress or finished.
2. WHEN the user selects an in-progress Game_Session, THE App SHALL open the Score_Entry_Screen for that Game_Session.
3. WHEN the user selects a finished Game_Session, THE App SHALL open the Final_Score_Screen for that Game_Session.
4. WHEN the user requests deletion of a Game_Session, THE App SHALL display a confirmation prompt before deleting.
5. WHEN the user confirms deletion of a Game_Session, THE Session_Store SHALL remove the Game_Session.

### Requirement 8: Calculate Final Scores

**User Story:** As a board game player, I want to press "Who Won" once scoring is done and see everyone's totals, so that we know who won without doing the math ourselves.

#### Acceptance Criteria

1. THE Score_Entry_Screen SHALL display a "Who Won" button.
2. WHEN the user presses the "Who Won" button, THE Score_Calculator SHALL compute each Player_Total as the sum of that Player's Score_Entries, treating empty Score_Entries as 0.
3. WHEN the user presses the "Who Won" button while one or more Score_Entries are empty, THE App SHALL display a prompt stating the number of empty Score_Entries and offering to continue or return to score entry.
4. WHEN the Player_Totals are computed, THE App SHALL mark the Game_Session as finished and navigate to the Final_Score_Screen.
5. THE Final_Score_Screen SHALL list every Player with the Player_Total, ordered from best to worst per the Game_Session's Win_Rule (highest first for "Highest score", lowest first for "Lowest score").
6. THE Final_Score_Screen SHALL display a per-Scoring_Category subtotal for each Player.
7. THE Final_Score_Screen SHALL identify the Winner.
8. IF two or more Players share the Best_Total, THEN THE Final_Score_Screen SHALL identify all of those Players as tied Winners.
9. WHEN the user chooses to edit scores from the Final_Score_Screen, THE App SHALL mark the Game_Session as in progress and return to the Score_Entry_Screen.
10. FOR ALL Game_Sessions, the sum of all Player_Totals computed by the Score_Calculator SHALL equal the sum of all Score_Entry values in the Game_Session (invariant).
11. FOR ALL Game_Sessions, reordering the Players or Scoring_Categories SHALL leave each Player_Total and the set of Winners unchanged (confluence property).
