# Contributing to The Coffee Roaster

Thank you for your interest in contributing to **The Coffee Roaster**! This project is an open-source, 100% offline Android coffee roasting journal and live roasting guide tailored for the **Fresh Roast SR800**.

---

## Project Scope & Core Principles

Before opening an issue or pull request, please review our architectural boundaries so contributions stay aligned with the project's purpose:

1. **Offline Guide & Journal Only**: The app is a human-operated roasting guide and journal—**not** an automated roaster controller. Never add network permissions (`android.permission.INTERNET`), cloud sync, user accounts, telemetry, or Bluetooth/USB hardware control.
2. **Visual-Only Alerts**: Due to inconsistent OEM audio/vibration stream throttling during active sessions, live step alerts are intentionally **visual-only** (synchronized 3-cycle `#EF9A9A` surface flash, countdown banner, and overdue badge) while respecting Android reduced-motion settings. Do not reintroduce audio tones or vibration alert dependencies.
3. **Historical Session Immutability**: Past `RoastSession` records store immutable snapshots (`beanNameSnapshot`, `beanBrandSupplierSnapshot`, `profileNameSnapshot`, `plannedStepsJson`). Modifying or deleting a `CoffeeBean` or `RoastProfile` must never alter or delete historical roast logs.
4. **Active Roasting Safety**: Live roasting controls must preserve high contrast and minimum `48dp` touch targets for safe one-handed operation alongside physical roasting equipment.
5. **Focused Feature Set**: Bean inventory/stock weight tracking, analytics dashboards, and AI features are out of scope.

---

## Development Setup

### Prerequisites
- **JDK**: Java 25 (Android Studio's bundled `jbr` or auto-provisioned via `gradle/gradle-daemon-jvm.properties`)
- **Android Studio**: Meerkat / Narwhal (2025+) or newer
- **Android SDK**: `minSdk = 26` (Android 8.0), `compileSdk = 37`, `targetSdk = 37`

### Building & Testing Locally

1. Fork and clone the repository:
   ```bash
   git clone https://github.com/verlhum/TheCoffeeRoaster.git
   cd TheCoffeeRoaster
   ```
2. Run the unit and Robolectric test suite:
   ```bash
   ./gradlew testDebugUnitTest
   ```
3. Assemble a debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```

---

## Code & Database Guidelines

- **Architecture**: Follow the existing Kotlin + Jetpack Compose (Material 3) + MVVM (`ViewModel`, `StateFlow`, `CoffeeRoasterRepository`) structure.
- **Room Database Migrations**:
  - Schema exports are tracked under `app/schemas/com.example.coffeeroaster.data.database.AppDatabase/`.
  - Any schema change **must** increment `AppDatabase` version, provide an explicit non-destructive `Migration`, commit the exported Room schema JSON, and include a Robolectric migration unit test verifying zero data loss.
- **Backup Compatibility**: Any persisted entity change must maintain backward-compatible parsing in `BackupManager` and include round-trip unit test coverage.
- **No Secrets or Machine Paths**: Never commit `local.properties`, keystores (`*.jks`, `*.keystore`), signing passwords, or private backup/database files.

---

## Testing Policy

- **Bounded Coroutine Execution**: Never call `TestCoroutineScheduler.advanceUntilIdle()` while an active infinite coroutine ticker (such as `ActiveRoastManager`'s 1-second timer loop) is running. Use bounded virtual-time steps (`advanceTimeBy(...)`), `runCurrent()`, or deterministic state updates.
- **Clean Teardown**: Always call `manager.clearState()`, `database.close()`, and `Dispatchers.resetMain()` in `@After` teardown methods.
- **Fast Feedback**: Keep individual unit/Robolectric tests under 2 seconds and the full `testDebugUnitTest` suite bounded and deterministic.

---

## Submitting a Pull Request

1. Create a focused topic branch from `main` (for example, `fix/session-filter-reset` or `docs/sr800-tips`).
2. Ensure `./gradlew testDebugUnitTest` and `./gradlew :app:assembleDebug` succeed cleanly with zero regressions.
3. Describe **what** changed, **why** it changed, and **how** it was verified (distinguishing automated test results from physical device checks).
4. By submitting a contribution, you agree that your work will be licensed under the repository's [MIT License](LICENSE).
