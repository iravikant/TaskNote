# TaskNote 1.2

**Organize your day. Capture your ideas. Keep score with confidence.**

![Version](https://img.shields.io/badge/version-0.22-B87333?style=flat-square)
![Platform](https://img.shields.io/badge/platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white)
![Language](https://img.shields.io/badge/language-Kotlin-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square)
![SDK](https://img.shields.io/badge/Android%20SDK-36-3DDC84?style=flat-square)
![JDK](https://img.shields.io/badge/JDK-17-E76F00?style=flat-square)

TaskNote is a native Android productivity and match-scoring application that combines task management, flexible notes, checklists, four-player scorekeeping, statistics, and shareable scorecard reports in a single, thoughtfully designed experience. Built with Kotlin and Jetpack Compose, it features a warm glass-inspired interface, intuitive navigation, responsive animations, and reliable editing workflows.

## Table of contents

- [Features](#features)
- [Getting started](#getting-started)
- [Architecture](#architecture)
- [Scorecard and reports](#scorecard-and-reports)
- [Design system](#design-system)
- [Testing](#testing)
- [Roadmap](#roadmap)

## Features

### Task management

- Create, edit, duplicate, pin, archive, complete, and delete tasks.
- Organize tasks by due date, priority, and subtasks.
- Sort using Smart, Due, Priority, Title, or Newest.
- Use long-press selection to perform bulk actions, including completion, pinning, archiving, and deletion.
- Swipe left to delete a task, with an Undo snackbar for recovery.
- Clear completed tasks and use undo/redo while editing.
- Receive a confirmation before discarding unsaved task edits.

### Notes and checklists

- Create and edit notes in dedicated, full-screen editors.
- Automatically save changes after a short debounce, when the app stops, and when exiting the editor.
- Avoid duplicate notes and discard empty notes automatically.
- Convert plain text to a checklist and back.
- Personalize notes with colours and pin important notes in a separate section.
- Select and manage multiple notes in bulk.
- Undo and redo edits, or restore deleted notes through the Undo snackbar.

### Quick add

Add tasks with natural-language shortcuts in the one-line input bar.

| Shortcut | Meaning |
| --- | --- |
| `tomorrow` | Set a due date for tomorrow |
| `#tag` | Add a tag |
| `!!` | Set priority |

For example:

```text
Submit project report tomorrow #work !!
```

The floating action menu also opens full creation forms:

| Task | Note |
| --- | --- |
| Title | Title |
| Description | Body |
| Due date | Checklist |
| Priority | Colour |

### Match scoring and statistics

- Record four-player matches, bids, tricks, points, and rounds.
- Manage bids through a shared workflow: **Set bids → Change bids once → Lock bids**.
- Review standings with tied ranks, match highlights, and detailed statistics.
- Swipe left to delete matches; undo the deletion of a task, note, round, or match.
- Export consistent scorecards as paginated A4 PDFs or images.
- Celebrate the final result with haptic feedback, confetti, and an animated winner card.

## Getting started

### Prerequisites

| Requirement | Version |
| --- | --- |
| Android Studio | Version compatible with Android SDK 36 |
| Java Development Kit | JDK 17 |
| Android SDK | API level 36 |
| Test device | Android device or emulator |

### Run locally

1. Open the project directory in Android Studio.
2. Configure Gradle to use JDK 17.
3. Install Android SDK 36 from the SDK Manager if necessary.
4. Sync the project with Gradle.
5. Select an emulator or connected Android device and click **Run**.

### Build from the command line

From the project root, use the Gradle wrapper:

```bash
# macOS / Linux
./gradlew assembleDebug
```

```powershell
# Windows
.\gradlew.bat assembleDebug
```

### Continuous integration

The project can also be built using its GitHub Actions workflow. Open the repository's **Actions** tab to review workflow runs and build results.

## Architecture

TaskNote uses Jetpack Compose for UI, Navigation Compose for screen navigation, and screen-level ViewModels with StateFlow for reactive state management.

```mermaid
flowchart TD
    A[Compose UI] -->|User actions| B[Screen ViewModels]
    B -->|StateFlow| A
    C[SavedStateHandle] <-->|Filter state| B
    A --> D[Navigation Compose]
    D --> E[Five tabs and detail screens]
    F[Report model] --> G[On-screen scorecard]
    F --> H[A4 PDF export]
    F --> I[Image export]
```

### Navigation

Defined in `Nav.kt`, the navigation system supports five primary tabs and pushed detail destinations.

| Route | Destination |
| --- | --- |
| `task/{id}` | Task editor |
| `note/{id}` | Note editor |
| `match/{id}` | Match details |
| `new_match` | New match |
| `stats` | Statistics |

- Individual tabs preserve their scroll positions and filters.
- Tapping the active tab scrolls it to the top.
- Back navigation from a non-Home tab returns to Home; Back from Home exits the app.
- Predictive back is enabled.
- Double-tap protection prevents duplicate push and pop operations.
- The floating navigation bar hides on detail screens and when the keyboard is open.

### State management

Screen-level ViewModels expose UI state via `StateFlow`. The screen state types include:

- `HomeUi`
- `TasksUi`
- `NotesUi`
- `MatchUi`
- `StatsUi`

Filters are stored in `SavedStateHandle` to survive configuration changes and process recreation.

### Editing, persistence, and recovery

- Task and note editors are dedicated screens rather than dialogs.
- Editor undo/redo groups consecutive typing within a single field into one history step.
- Deletion recovery is handled through snackbar actions in `Messenger.kt`.
- Database version **9** introduces task subtasks through a data-preserving migration.
- Note autosaving is debounced and also triggered on stop and exit.

### Key source files

| File | Responsibility |
| --- | --- |
| `Nav.kt` | Navigation routes, tabs, and transitions |
| `Messenger.kt` | Snackbar messaging and deletion undo |
| `Report.kt` | Shared scorecard report model |
| `ReportUi.kt` | On-screen scorecard presentation |
| `ReportRender.kt` | PDF and image report rendering |
| `Design.kt` | Reusable design-system elements |
| `Theme.kt` | Application theme and colours |
| `Ui.kt` | Shared UI components |

## Scorecard and reports

The shared `Report` model is the single source of truth for:

- Player standings, including tied ranks.
- Every player's bids, tricks, and points for each round.
- Match highlights.

The same report data powers all three output formats, keeping the on-screen scorecard and exported reports consistent.

| Format | Output |
| --- | --- |
| On-screen | Interactive app scorecard |
| PDF | Paginated A4 report |
| Image | Shareable scorecard image |

## Design system

### Warm glass theme

TaskNote's visual identity is built around a warm cream or deep brown background, peach-toned glows, two flowing curves, and translucent frosted surfaces with bright rims. The default brand palette blends deep copper, copper, and amber through `brandFor`.

| Element | Design |
| --- | --- |
| Background | Light or dark page colour with three soft colour glows |
| Cards | Frosted glass or solid neutral surfaces, subtle borders and shadows |
| Typography | Full type scale with heavier headlines |
| Navigation | Frosted copper-to-gray pill with outline icons |
| Active tab | Glowing copper tile that moves with a spring animation; only the active tab shows its name |
| Accent | Configurable brand colours shared via `LocalBrand` |

The brand gradient blends the selected accent with two neighbouring hues (for example, blue, indigo, and violet). All gradients read from `LocalBrand` so changing the accent recolours the entire app. Existing installations with an older saved accent are migrated once to the new default through the `palette` preference.

### Reusable components

The shared design system includes:

| Component | Purpose |
| --- | --- |
| `AppCard` | Solid content surfaces with neutral hairline outlines, soft shadows, and colour reserved for meaning |
| `MetaChip`, `AppChip` | Metadata, tags, and compact actions |
| `RoundCheck` | Completion and checklist controls |
| `ProgressRing` | Visual progress indicator |
| `GradientButton`, `SoftButton` | Primary and secondary actions |
| `AppDialog`, `Confirm` | Consistent dialogs and confirmations |
| `GradientText` | Brand-styled text |
| Gradient FAB and navigation | Unified primary navigation and creation actions |

### Branding

| Asset | Usage |
| --- | --- |
| `drawable-nodpi/orb.png` | Brand orb and floating action button |
| `ic_launcher_fg.png` | Adaptive launcher icon foreground |
| `logo_full.png` | In-app splash, Settings, and About |

The launch sequence uses AndroidX Core SplashScreen to show the orb against a dark brown background, followed by `SplashOverlay`, which animates the full logo over a golden glow on fresh launches only.

### Motion and interactions

- Tab transitions use fade-through animations.
- Detail screens slide in with parallax; Back reverses the transition.
- The floating menu expands from the brand orb, dims the background, and animates its rows in sequence.
- The menu dismisses on an outside tap, item selection, or drag. The draggable orb glides to the nearest screen edge.
- Gradient buttons bounce on press.
- Final score submission features a shimmer sweep, haptic feedback, and a `CelebrationOverlay` with confetti, a ring pulse, and an animated winner card.
- Edge-to-edge content, transparent system bars, and launch styling that avoids a white flash in dark mode complete the experience.

## Testing

The project includes the following test suites:

| Test suite | Area |
| --- | --- |
| `ScoringTest` | Match scoring |
| `RuleTest` | Scoring and game rules |
| `StatsTest` | Statistics |
| `RoutesTest` | Navigation routes |
| `ReportTest` | Scorecard reports |
| `ChecklistTest` | Checklist behaviour |
| `UndoHistoryTest` | Undo and redo history |
| `QuickParseTest` | Quick-add input parsing |

Run debug unit tests using:

```bash
# macOS / Linux
./gradlew testDebugUnitTest
```

```powershell
# Windows
.\gradlew.bat testDebugUnitTest
```

Alternatively, run the test classes directly from Android Studio.

## Roadmap

The following improvements are planned:

- [ ] Introduce Hilt for dependency injection.
- [ ] Add a dedicated repository layer.
- [ ] Expand test coverage with instrumented UI tests.

---

**TaskNote 0.22** · Productivity, notes, and match scoring for Android.
