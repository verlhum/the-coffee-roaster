# AGENTS.md - The Coffee Roaster Architecture & Development Guide

## Project Overview

**The Coffee Roaster** (`applicationId = "com.verlhum.coffeeroaster"`, `v1.0.1`, `versionCode = 11`) is a native, 100% offline Android application serving as a coffee roasting journal and live visual roasting guide specifically tailored for home roasters using the **Fresh Roast SR800** coffee roaster.

> **Scope Boundary**: The application is an **offline roasting guide and journal**, NOT an automated roaster controller. It has zero network permissions, zero hardware/sensor connectivity, and uses **visual-only** live step alerts.

---

## Technical Stack & Build Configuration

- **Language:** Kotlin `2.2.10`
- **Build System:** Gradle (Kotlin DSL) with Android Gradle Plugin `9.4.1` & KSP `2.3.15`
- **SDK Levels & Identity:** `applicationId = "com.verlhum.coffeeroaster"`, internal Kotlin `namespace = "com.example.coffeeroaster"`, `minSdk = 26` (Android 8.0+), `compileSdk = 37`, `targetSdk = 37`
- **UI Framework:** Jetpack Compose (`compose-bom = 2026.02.01`) with Material 3 & `material-icons-extended = 1.7.8`
- **Navigation:** Jetpack Navigation Compose (`2.10.2`)
- **Architecture Pattern:** Single-Activity MVVM (`ViewModel`, `StateFlow`, Coroutines, Repository pattern)
- **Database:** Room SQLite (`2.8.5`) at **Schema Version 3** (`exportSchema = true` under `app/schemas/`)
- **Preferences / Recovery Storage:** Jetpack DataStore Preferences (`1.3.0`)
- **Network / Backend:** NONE (`android.permission.INTERNET` omitted)

### Core Architectural Constraints

1. **Historical Immutability:** Historical roast sessions store snapshots (`beanNameSnapshot`, `beanBrandSupplierSnapshot`, `profileNameSnapshot`, `plannedStepsJson`) at completion time with `ON DELETE SET NULL` foreign keys to `coffee_beans` and `roast_profiles`. Editing or deleting a `CoffeeBean` or `RoastProfile` never modifies, corrupts, or deletes past `RoastSession` records.
2. **Offline Only:** All state resides in Room (`coffee_roaster.db`) and DataStore (`active_roast_prefs`). Portable backups use user-selected JSON files via Android's Storage Access Framework (`SAF`).
3. **Visual-Only Active Roasting Safety:** High-contrast UI, `>= 48dp` touch targets, `FLAG_KEEP_SCREEN_ON`, and synchronized 3-cycle `#EF9A9A` surface flashing across root background and card containers. No audio or vibration hardware stream dependencies.
4. **Excluded Features:** Do not add bean stock/inventory tracking, analytics dashboards, Bluetooth/USB temperature probe integration, automated hardware control, AI features, or cloud sync.
5. **Clean User Data:** Never ship hardcoded sample records in production databases or screens.

---

## Package & Module Architecture

```text
app/src/main/java/com/example/coffeeroaster/
├── MainActivity.kt                      # Single-Activity Compose host with edge-to-edge theming
├── data/
│   ├── backup/BackupManager.kt          # Format v1 JSON export, validation, & transactional restore
│   ├── database/
│   │   ├── AppDatabase.kt               # Room DB v3 + non-destructive MIGRATION_1_2 & MIGRATION_2_3
│   │   ├── converter/Converters.kt      # TypeConverters for RoastLevel, SessionEventType, StepTimingReference
│   │   ├── dao/                         # CoffeeBeanDao, RoastProfileDao, RoastSessionDao, TastingNoteDao
│   │   ├── entity/                      # 6 Room entities (beans, profiles, steps, sessions, events, notes)
│   │   └── relation/                    # ProfileWithSteps, SessionWithEventsAndNotes, CoffeeBeanWithProfilesAndSessions
│   ├── model/                           # Domain enums, DataValidator, SessionToProfileConverter
│   ├── repository/                      # CoffeeRoasterRepository interface & CoffeeRoasterRepositoryImpl
│   └── roast/                           # ActiveRoastState, ActiveRoastManager (monotonic ticker), ActiveRoastPreferences
├── service/
│   └── ActiveRoastService.kt            # Silent foreground service maintaining ongoing live timer notification
└── ui/
    ├── components/                      # CoffeeTopBar, CoffeeBottomBar, CoffeeVisuals, RoastLevelBadge, RestorePreviewDialog
    ├── navigation/                      # Screen routes & TheCoffeeRoasterApp NavHost + SAF launchers
    ├── screens/                         # beans/, profiles/, roast/, history/ Compose screens
    ├── theme/                           # Warm coffee Material 3 Color, Type, & Theme (Light/Dark)
    └── viewmodel/                       # Screen ViewModels & CoffeeRoasterViewModelFactory
```

---

## Visual Design System & Branding

| Color Role | Color Hex | Usage |
| :--- | :--- | :--- |
| **Espresso Brown** | `#4E342E` | Primary color, headers, primary buttons |
| **Roasted Coffee** | `#795548` | Secondary color, card accents, secondary badges |
| **Warm Cream** | `#FAF6F0` | Light background, main surface |
| **Soft Beige** | `#EFE6DA` | Surface variant, card containers, input fields |
| **Caramel Accent** | `#C68B59` | Tertiary color, active highlights, CTA accents |
| **Dark Espresso Text** | `#2D2118` | Primary readable body text |
| **Visual Step Alert Flash** | `#EF9A9A` | 3-cycle (400ms ON / 400ms OFF) root + card surface due/overdue alert |

Supported `RoastLevel` badges: `LIGHT` (`#D2B48C`), `MEDIUM_LIGHT` (`#B8860B`), `MEDIUM` (`#A0522D`), `MEDIUM_DARK` (`#7C3F00`), `DARK` (`#3D2314`).

---

## Relational Database Schema (Room v3)

```text
+-------------------+       1:N (CASCADE)     +---------------------+       1:N (CASCADE)     +---------------------+
|   coffee_beans    |-----------------------> |   roast_profiles    |-----------------------> |    profile_steps    |
+-------------------+                         +---------------------+                         +---------------------+
| id (PK)           |                         | id (PK)             |                         | id (PK)             |
| name              |                         | bean_id (FK)        |                         | profile_id (FK)     |
| brandSupplier     |                         | name                |                         | elapsedTimeSeconds  |
| country           |                         | targetRoastLevel    |                         | fanSetting (1-9)    |
| region            |                         | startWeightGrams    |                         | powerSetting (1-9)  |
| processMethod     |                         | notes               |                         | instructions        |
| notes             |                         | isFavorite          |                         | isCooling           |
| isFavorite        |                         | isArchived          |                         | timing_reference    | (v2)
| createdAt         |                         | createdAt           |                         +---------------------+
| updatedAt         |                         | updatedAt           |
+-------------------+                         +---------------------+
          |                                              |
          | 1:N (SET NULL)                               | 1:N (SET NULL)
          v                                              v
+-------------------------------------------------------------------+
|                          roast_sessions                           |
+-------------------------------------------------------------------+
| id (PK)                                                           |
| bean_id (FK, nullable, ON DELETE SET NULL)                        |
| source_profile_id (FK, nullable, ON DELETE SET NULL)              |
| beanNameSnapshot, beanBrandSupplierSnapshot, profileNameSnapshot  |
| roastDate, startingWeightGrams, finishedWeightGrams               |
| actualRoastLevel, totalDurationSeconds                            |
| firstCrackSeconds, secondCrackSeconds, coolingStartSeconds        |
| notes                                                             |
| planned_steps_json (immutable JSON snapshot of planned timeline)  | (v3)
+-------------------------------------------------------------------+
                 |                                      |
                 | 1:N (CASCADE)                        | 1:N (CASCADE)
                 v                                      v
      +--------------------+                 +--------------------+
      |   session_events   |                 |   tasting_notes    |
      +--------------------+                 +--------------------+
      | id (PK)            |                 | id (PK)            |
      | session_id (FK)    |                 | session_id (FK)    |
      | elapsedTimeSeconds |                 | tastingDate        |
      | eventType          |                 | notes (free-form)  |
      | fanSetting         |                 | rating (1-5, opt)  |
      | powerSetting       |                 +--------------------+
      | notes              |
      +--------------------+
```

### Non-Destructive Schema Migrations
- `MIGRATION_1_2`: `ALTER TABLE profile_steps ADD COLUMN timing_reference TEXT NOT NULL DEFAULT 'ROAST_START'`
- `MIGRATION_2_3`: `ALTER TABLE roast_sessions ADD COLUMN planned_steps_json TEXT DEFAULT NULL`

---

## Active Roasting Alert Design Policy (Visual Alerts Only)

- **Design Rationale**: Physical testing across Android OEMs demonstrated inconsistent audio and vibration delivery due to manufacturer stream policies. To ensure predictable, zero-dependency behavior, step alerts are **exclusively visual**.
- **Alert Behavior**:
  - **3-Cycle Synchronized Surface Flash**: Root screen background and card containers transition simultaneously to `#EF9A9A` for `400ms ON / 400ms OFF × 3` when a scheduled step becomes due or when tapping **Next** exposes an already-overdue step.
  - **Reduced-Motion Compliance**: Checks `Settings.Global.ANIMATOR_DURATION_SCALE`; when `0`, skips flashing and renders static overdue container styling (`errorContainer` + `+MM:SS OVERDUE`).
  - **Explicit Confirmation**: Steps advance one at a time only on an explicit **Next** tap (with a 500ms double-tap guard).
  - **First Crack Cutoff**: Recording **1st Crack** terminates guided step prompts, leaves unconfirmed later steps uncompleted in Planned vs. Actual comparisons, and switches the primary 56sp display to **Development Time** (`00:00` counting upward).

---

## Testing Policy & Execution Guidelines

1. **No Unbounded Scheduler Advancement**:
   - Never invoke `TestCoroutineScheduler.advanceUntilIdle()` while `ActiveRoastManager`'s 1-second coroutine ticker loop is active.
   - Use bounded virtual-time steps (`advanceTimeBy(...)`), `runCurrent()`, or deterministic test helpers (`setSimulatedDurationForTesting`).
2. **Deterministic Coroutine Test Scope**:
   - Configure `UnconfinedTestDispatcher` or `StandardTestDispatcher` via `Dispatchers.setMain` / `Dispatchers.resetMain` in `@Before` / `@After`.
3. **Clean State Teardown**:
   - Always invoke `manager.clearState()` and `database.close()` in `@After` to prevent state or coroutine leaks across tests.
4. **Execution Time Limits**:
   - Individual unit & Robolectric tests must complete in `< 2 seconds`, with the full `testDebugUnitTest` suite completing deterministically within bounded wall-clock time.

---

## Verification & Release Status (`v1.0.1`)

### Verified Functionality
- **Automated Unit & Robolectric Suite (`app/src/test/`)**:
  - Domain model & `DataValidator` boundary checks (fan/power 1–9, ratings 1–5, weight loss %, days since roast, development duration, DTR %).
  - Shared `@Composable fun RoastLevelSelector`: Single-line non-wrapping labels (`singleLine = true`, `softWrap = false`), horizontal scrollability (`horizontalScroll`), and automatic scroll animation bringing selected roast level into view upon opening.
  - Room CRUD, chronological step sorting, profile duplication, and historical session immutability across bean/profile edits and deletions.
  - File-backed SQLite persistence across database close/reopen cycles.
  - Non-destructive Room migrations (`v1 -> v2 -> v3` and `v2 -> v3`) preserving all existing rows across all 6 tables.
  - Active roasting state machine: prepared `00:00` launch, manual & guided execution, explicit **Next** step advancement, First Crack development timer switch, Second Crack non-interrupting milestone, cooling duration freeze, accidental event undo, and idempotent session completion.
  - Navigation back-stack integrity across **Beans**, **Roast**, and **History** tabs before, during, and after roasting sessions.
  - Full-fidelity JSON backup export, validation, transactional restore, rollback on failure, active-roast operation guard, archived profile preservation, `plannedStepsJson` preservation, recorded events, and tasting notes.
- **Physical Device Verification Completed**:
  - Synchronized 3-cycle `#EF9A9A` visual flashing alerts verified on physical Android hardware without child card concealment.
- **Instrumented Compose UI Suite (`app/src/androidTest/`)**:
  - Verified 8/8 passing tests across `ExampleInstrumentedTest`, `BeanAndProfileUiTest`, and `Phase7AComposeUiTest` (`connectedDebugAndroidTest` on Android 17 / API 37), covering `com.verlhum.coffeeroaster` runtime package identity, bean cards, SR800 control rows, pre-roast setup, roast completion dialog, tasting note cards/dialogs, and restore preview dialog, with debug-only screen-wake/lock-screen resilience (`app/src/debug/AndroidManifest.xml`).

### Remaining Physical Device Verification (Recommended Post-Build Check)
- Full end-to-end physical device live roast session using the signed `1.0.0` release APK alongside the Fresh Roast SR800 to confirm thermal/ambient readability, one-handed touch ergonomics over a full roast + cooling cycle, and JSON backup migration on user hardware.
