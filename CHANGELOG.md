# Changelog

All notable changes to **The Coffee Roaster** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.1] - 2026-12-16 — Focused UI Bug Fix Release

Maintenance bug fix release (`versionName = "1.0.1"`, `versionCode = 11`, `BUILD_IDENTIFIER = "1.0.1-release"`).

### Fixed
- **Roast Level Selector Layout & Accessibility**:
  - Resolved physical device layout defect where compound roast level labels (e.g. `Medium-Dark`) wrapped mid-word or pushed `Dark` off-screen on narrow displays and increased font sizes.
  - Implemented shared `@Composable fun RoastLevelSelector`: a single-line, horizontally scrollable choice component (`singleLine = true`, `maxLines = 1`, `softWrap = false`) with smooth animated auto-scrolling to bring the selected roast level into view upon opening.
  - Refactored all roast level selectors across Profile Editor (`ProfileEditScreen`), Session Completion (`RoastScreen`), Session Metadata Editor (`SessionDetailScreen`), Bean Library (`BeanLibraryScreen`), and Session History (`HistoryScreen`).

## [1.0.0] - 2026-12-16 — Initial Public Release

Initial public open-source release of **The Coffee Roaster** (`applicationId = "com.verlhum.coffeeroaster"`, `versionName = "1.0.0"`, `versionCode = 10`, `BUILD_IDENTIFIER = "1.0.0-release"`).

> **Scope**: Offline coffee roasting guide and journal tailored for the Fresh Roast SR800 — not an automated roaster controller. Step alerts are visual-only.

### Added
- **Green Bean Collection Journal**:
  - Offline catalog for green coffee beans with required Name and Brand/Supplier fields plus optional Country, Region, Process Method, Notes, favorites, and search/roast-level filtering.
- **Reusable Roast Profiles & SR800 Timeline Editor**:
  - Chronological `MM:SS` timeline editor tailored to Fresh Roast SR800 fan (`1`–`9`) and power (`1`–`9`) settings.
  - Mandatory `00:00` charge step, duplicate timestamp validation, cooling step support, and derived planned roast duration.
  - Profile actions for Start Roast, Edit, Favorite, Archive/Unarchive, Independent Duplication, and Delete.
- **Live Guided & Manual Roasting Modes**:
  - Direct profile launch into a prepared `00:00` session (`Start Timer` begins timing; discarding a prepared session creates no historical record).
  - Monotonic live timer (`SystemClock.elapsedRealtime()`) displayed in 56sp bold typography with screen wake lock (`FLAG_KEEP_SCREEN_ON`).
  - **Visual-Only Step Alerts**: 3-cycle direct surface color flash (`#EF9A9A`, 400ms ON / 400ms OFF × 3) synchronized across the root screen background and card containers so child cards never obscure due/overdue alerts; respects Android reduced-motion (`ANIMATOR_DURATION_SCALE`) settings.
  - **Explicit Manual Step Advancement**: Steps never auto-advance; tapping **Next** confirms one step at a time, logs actual elapsed confirmation time, and highlights overdue adjustments (`+MM:SS OVERDUE`).
  - **First Crack Development Timer**: Recording **1st Crack** ends guided step progression without falsely confirming remaining steps, switches the primary display to **Development Time** (`00:00` counting upward), and retains total elapsed roast time in secondary text.
  - **Second Crack & Cooling Milestones**: Recording **2nd Crack** logs the milestone without interrupting Development Time; **Begin Cooling** freezes roast and development durations while tracking cooling time at `Fan 9 / Power 1`.
  - **Process Death Recovery & Foreground Service**: Incremental DataStore persistence (`ActiveRoastPreferences`) with reboot detection and ongoing silent `ActiveRoastService` status notification.
- **Session History, Planned vs. Actual Comparison & Tasting Notes**:
  - Reverse-chronological roast log with search and filtering, plus top-bar **About** dialog displaying version metadata.
  - Immutable historical snapshots (`beanNameSnapshot`, `beanBrandSupplierSnapshot`, `profileNameSnapshot`, `plannedStepsJson`) preserved even if source beans or profiles are edited or deleted.
  - Planned vs. Actual Profile Execution comparison table distinguishing early, on-time, late, and uncompleted steps alongside Weight Loss %, Development Duration, and Development Time Ratio (DTR %).
  - Multiple dated free-form tasting notes per session with optional 1–5 star ratings, days-since-roast calculation, and mean session rating.
  - **Save Session as Profile** converter generating a reviewable draft profile from actual recorded fan/power events.
- **Offline JSON Backup & Restore**:
  - Local export (`TheCoffeeRoaster-YYYY-MM-DD-HHmmss.json`, Format v1) and import via Android Storage Access Framework (`SAF`), including active and archived profiles, planned timeline snapshots, recorded events, and tasting notes.
  - Pre-restore format, field, and foreign-key validation, Restore Preview Dialog with record counts and overwrite warning, transactional restoration with automatic rollback on failure, and active-roast operation guards.
- **Branding, Licensing & Automated Verification**:
  - Custom coffee-themed adaptive launcher icon (`Espresso Brown` & `Warm Cream` with `Caramel Accent` aroma wisps), Android 13+ monochrome themed icon, and `mdpi`–`xxxhdpi` `.webp` fallbacks.
  - Non-destructive Room SQLite schema exports and migrations (`v1 -> v2 -> v3`), Robolectric unit/migration/backup suite, and Compose instrumented UI tests.
  - MIT `LICENSE`, third-party `NOTICE` & `THIRD_PARTY_NOTICES.md` (plus packaged `META-INF/THIRD_PARTY_NOTICES.txt`), `README.md`, `CONTRIBUTING.md`, and `AGENTS.md`.
