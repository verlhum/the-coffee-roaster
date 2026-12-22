# The Coffee Roaster

> **Native Offline Coffee Roasting Journal & Live Visual Roasting Guide for Android**  
> Purpose-built for home coffee roasters operating the **Fresh Roast SR800**.

[![License: MIT](https://img.shields.io/badge/License-MIT-795548.svg)](LICENSE)
[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-4E342E.svg)](app/build.gradle.kts)
[![Offline: 100%](https://img.shields.io/badge/Network-100%25%20Offline-C68B59.svg)](#-privacy--permissions)

---

## ☕ Overview

**The Coffee Roaster** is a 100% offline native Android application built with Kotlin, Jetpack Compose (Material 3), and Room. It helps home roasters catalog green coffee beans, design repeatable Fresh Roast SR800 fan and power timelines, run guided or free-form live roasting sessions with high-visibility visual alerts, compare planned vs. actual roast execution, log dated cupping/tasting notes, and export or restore portable JSON backups locally.

> [!IMPORTANT]
> **Scope & Physical Safety Disclaimer**  
> **The Coffee Roaster is an offline roasting guide and journal — NOT an automated roaster controller.**  
> - It **does not** connect to, power, or control the Fresh Roast SR800 or any external thermocouple/Bluetooth/USB hardware. You make every fan and heat adjustment manually on the physical roaster.  
> - **All step alerts are visual-only** (synchronized screen/card color flash, countdown timer, and overdue badge — no audio or vibration alerts).  
> - Never leave a coffee roaster unattended during operation. Always follow the roaster manufacturer's fire and ventilation safety instructions.

---

## ✨ Key Features

- **Green Bean Collection Journal**
  - Catalog green coffee beans by Name and Brand/Supplier (required), plus optional Country, Region, Processing Method, favorites, and origin notes.
  - Search and filter your bean collection by roast level or favorite status.
  - Note: Designed strictly as a bean reference journal (does not track green bean inventory/stock weights).
- **Reusable Roast Profiles & Timeline Editor**
  - Build `MM:SS` roasting timelines using SR800 **Fan (1–9)** and **Power (1–9)** settings, step instructions, and optional cooling steps.
  - **Dropdown step entry**: Minutes (`0`–`20`), Seconds (`0`–`55` in 5-second increments), Fan (`1`–`9`), and Power (`1`–`9`). Existing steps saved at other times (e.g. `02:17` or `25:00`) are preserved exactly and stay selectable — never silently rounded.
  - **After First Crack steps**: Each step has an **After First Crack** toggle. Off = time from roast start; On = time from the moment you record 1st Crack (`1st Crack +00:00` means "adjust immediately at first crack"). Cooling steps can be first-crack-relative too, and cooling steps hide the fan/power inputs.
  - Roast-start steps are listed before first-crack-relative steps, each group in chronological order. A Roast Start `00:00` step is required; duplicate times are rejected within a group but allowed across groups (e.g. `02:00` and `1st Crack +02:00`).
  - **Add Step** pre-fills the previous step's fan, power, time, and timing reference (cooling off, instructions blank); turning on **After First Crack** for a profile's first first-crack step resets the time to `00:00`.
  - Duplicate profiles independently, mark favorites, or archive retired profiles without losing historical data.
- **Live Guided & Manual Roasting Modes**
  - **Direct Prepared Launch**: Tapping **Start Roast** on a profile opens a prepared session at `00:00` with your bean, target roast level, charge weight, and initial fan/power ready—timing only begins when you tap **Start Timer**.
  - **56sp Monotonic Timer & Wake Lock**: Uses `SystemClock.elapsedRealtime()` for drift-free timing and keeps the screen awake (`FLAG_KEEP_SCREEN_ON`) while active.
  - **Visual-Only 3-Cycle Surface Flash**: When a scheduled step becomes due (or when confirming a step reveals an already-overdue next step), the root screen background and card surfaces synchronously flash muted red (`#EF9A9A`, 400ms ON / 400ms OFF × 3 cycles) and transition to a high-contrast overdue warning badge (`+MM:SS OVERDUE`). Respects Android reduced-motion (`ANIMATOR_DURATION_SCALE`) accessibility settings.
  - **Explicit Manual Step Confirmation**: Steps never auto-advance or auto-skip; each tap on **Next** confirms one step and logs the actual timestamp and fan/power adjustment.
  - **First Crack Development Time Counter**: Recording **1st Crack** switches the primary 56sp timer to **Development Time** (`00:00` counting upward) while showing total roast duration below. Any roast-start steps not yet confirmed are left **uncompleted** (never falsely confirmed).
  - **Guided Development Steps**: When all roast-start steps are confirmed, the guide shows **Waiting for First Crack**. Recording **1st Crack** immediately moves guidance to the profile's first-crack-relative steps: countdowns, due/overdue badges, and the 3-cycle flash are anchored to the *actual* first crack time, a `1st Crack +00:00` step is shown at once, and every adjustment still requires an explicit **Next**. Steps are never auto-confirmed or skipped, and cooling never starts on elapsed time alone. Confirming a cooling step starts the cooling timer and freezes roast and development durations. Profiles without first-crack-relative steps behave exactly as before (guidance ends at 1st Crack).
  - **Second Crack & Cooling Phase**: Recording **2nd Crack** logs the milestone without resetting Development Time. Tapping **Begin Cooling** freezes total roast and development durations, switches reference settings to `Fan 9 / Power 1`, and starts a dedicated cooling timer.
  - **Manual Roasting Mode**: Run unscripted roasts with large `-` / `+` SR800 Fan (1–9) and Power (1–9) touch controls, milestone buttons, observation notes, and accidental-event undo.
  - **Interruption Recovery**: Incrementally persists live session state to local DataStore Preferences and runs an ongoing silent foreground status notification so switching apps or transient process recreation does not lose an active roast.
- **Session History, Planned vs. Actual Comparison & Tasting Notes**
  - Reverse-chronological roast log with search (bean, supplier, profile) and filters.
  - **Calculated Roast Metrics**: Automatic Weight Loss %, Development Duration, and Development Time Ratio (DTR %).
  - **Immutable Historical Snapshots**: Editing or deleting a bean or profile never alters past roast sessions or their **Planned vs. Actual Profile Execution** comparison table (snapshots include each step's timing reference).
  - **Planned vs. Actual**: Actual confirmation times are recorded from roast start; development steps are compared against the session's actual first crack time. Steps are shown as confirmed (early / on time / late) or uncompleted, including roast-start steps skipped because first crack came early.
  - **Tasting & Cupping Log**: Attach multiple dated tasting notes with optional 1–5 star ratings, automatic days-since-roast calculation, and mean aggregate session rating.
  - **Save Session as Profile**: Convert any recorded manual or guided session's actual fan/power timeline into a new editable draft profile. Adjustments made after a recorded 1st Crack become first-crack-relative steps; actual times are kept exactly and no missing settings are invented.
- **100% Local JSON Backup & Restore**
  - Export full database snapshots (`TheCoffeeRoaster-YYYY-MM-DD-HHmmss.json`) and restore them via Android's Storage Access Framework (`SAF`) with pre-restore schema/foreign-key validation, record-count preview, overwrite confirmation, and transactional rollback protection.

---

## 📱 Screenshots

> *Screenshots below use the repository's `docs/screenshots/` asset paths. Capture and drop PNG screenshots from a physical device or emulator into `docs/screenshots/` prior to publishing the GitHub repository.*

| Bean Library & Profiles | Live Guided Roast (Visual Alert) | Session Summary & Planned vs. Actual |
| :---: | :---: | :---: |
| `docs/screenshots/01-bean-library.png` | `docs/screenshots/02-active-roast-alert.png` | `docs/screenshots/03-session-detail.png` |

---

## 🔥 Fresh Roast SR800 Compatibility

The application data model and controls are tailored specifically to the **Fresh Roast SR800** fluid-bed home coffee roaster:

| SR800 Control / Phase | App Representation |
| :--- | :--- |
| **Fan Speed (`1`–`9`)** | Validated integer range `1..9` across profile steps and manual controls |
| **Power / Heat (`1`–`9`)** | Validated integer range `1..9` across profile steps and manual controls |
| **Cooling Cycle** | Dedicated cooling step/milestone sets reference display to `Fan 9 / Power 1` while freezing roast & development durations |
| **Typical Batch Charge** | Optional starting/finished gram weights (`> 0g`) for automatic Weight Loss % calculation |

*Can be used with other manual Fresh Roast models that share 1–9 fan/power dials (such as the SR540), though UI labels and defaults reference the SR800.*

> **Trademark Notice**: *Fresh Roast* and *SR800* are trademarks of Home Roasting Supplies. **The Coffee Roaster** is an independent, community-developed open-source project and is not affiliated with, endorsed by, or sponsored by Home Roasting Supplies.

---

## 📦 Installation

### Requirements
- **Android 8.0 (Oreo / API Level 26)** or newer.

### Installing from GitHub Releases
1. Download the signed release APK (`TheCoffeeRoaster-v1.1.0.apk`) and its checksum file (`TheCoffeeRoaster-v1.1.0.apk.sha256`) from the repository's **Releases** page.
2. *(Recommended)* Verify the SHA-256 checksum before installing:
   ```bash
   sha256sum -c TheCoffeeRoaster-v1.1.0.apk.sha256
   ```
3. Transfer the APK to your Android device and open it (granting *"Install unknown apps"* permission if prompted).

### Upgrading from v1.0.x

`v1.1.0` installs directly over a signed `v1.0.0`/`v1.0.1` release (same application ID and signing key). The database stays at schema version 3 (the existing `timing_reference` column is reused), so all beans, profiles (including archived), sessions, and tasting notes are kept, and Format v1 backups remain compatible in both directions. Existing profiles keep their exact step times.

### Migrating Data from a Prior Debug Build to the Signed Release APK (`com.verlhum.coffeeroaster`)

Backup JSON files (`formatVersion = 1`) are application-ID-independent and fully compatible across pre-release and release builds:

- **Migrating from an earlier `com.example.coffeeroaster` pre-release debug build (Side-by-Side Safe Migration)**:
  1. Because `v1.0.0` uses the production application ID `com.verlhum.coffeeroaster`, Android installs it **alongside** any older `com.example.coffeeroaster` debug build without overwriting it.
  2. Open your old debug installation, ensure no active roast is running, tap **⋮ → Backup Data**, and save `TheCoffeeRoaster-YYYY-MM-DD-HHmmss.json` to local storage (e.g., `Downloads/`).
  3. Install and open the signed `v1.0.0` release APK (`com.verlhum.coffeeroaster`).
  4. Tap **⋮ → Restore Data**, select your `.json` backup file, verify the record counts in the **Restore Backup Data** preview dialog, and tap **Restore & Replace Data**.
  5. Once you have confirmed all beans, profiles, sessions, and tasting notes appear in `v1.0.0`, uninstall the old pre-release debug app.
- **Migrating from a locally built `com.verlhum.coffeeroaster` debug APK**:
  1. Android does not allow installing a release-signed APK directly over a debug-signed APK with the same `com.verlhum.coffeeroaster` application ID.
  2. Export **⋮ → Backup Data** first and verify the `.json` file is non-empty in your file manager.
  3. Uninstall the debug build, install the signed `TheCoffeeRoaster-v1.0.0.apk`, and import your backup via **⋮ → Restore Data**.

---

## 📖 Usage Guide

1. **Add a Green Bean**: Open the **Beans** tab, tap **+**, and enter the bean's Name and Brand/Supplier (plus optional origin, process, and notes).
2. **Create a Roast Profile**: Open a bean from your library and tap **Add Profile**. Set a target roast level, optional charge weight (e.g., `225g`), and timeline steps starting from `00:00`. Example:

   | Before First Crack | After First Crack (toggle on) |
   | :--- | :--- |
   | `00:00` Fan 9 / Power 4 | `+00:00` Fan 6 / Power 7 |
   | `02:00` Fan 9 / Power 6 | `+01:00` Fan 6 / Power 6 |
   | `03:30` Fan 8 / Power 7 | `+02:00` Cooling — *"Acceptable cooling range: 1:45–2:15 after first crack."* |
   | `05:00` Fan 7 / Power 8 | |
3. **Run a Roast**:
   - **Guided**: On the Bean Detail screen, tap **Start Roast** on any profile to load the prepared `00:00` screen. Dial your initial settings on the SR800 and tap **Start Timer** when charging/starting the roaster. When the screen flashes red (`#EF9A9A`) at a scheduled step, apply the setting on your SR800 and tap **Next**.
   - **Manual**: Tap **Start Manual Roast (No Profile)** on a Bean Detail screen (or use the **Roast** tab launcher) and log live Fan/Power adjustments with `-` / `+`.
4. **Track First Crack, Cooling & Completion**:
   - Tap **1st Crack** as audible first crack begins—the main clock switches to **Development Time** (`00:00` upward). If the profile has After First Crack steps, the guide jumps straight to them (timed from your actual first crack); apply each on the SR800 and tap **Next**. Otherwise guided step alerts stop.
   - Tap **Begin Cooling** when entering the SR800 cooling cycle; roast and development times freeze while cooling duration counts upward.
   - Tap **Finish & Save Roast** once cooling is complete, enter your finished bean weight, actual roast level, and roast notes, and save.
5. **Log Cupping Notes & Convert Profiles**:
   - Open any completed roast in the **History** tab to inspect DTR %, Weight Loss %, and Planned vs. Actual step timing.
   - Add dated **Tasting Notes** as the coffee degasses over subsequent days, or tap **Save Session as Profile** to turn a great roast into a reusable profile.

---

## ⚠️ Known Limitations

- **No Hardware Integration**: Does not read temperatures from thermocouples, Mastech/Artisan probes, USB serial adapters, or Bluetooth sensors, and cannot control roaster hardware.
- **Visual Alerts Only**: Step alerts intentionally do not play sound or trigger vibration, avoiding OEM audio-stream/Do-Not-Disturb inconsistencies. Keep your device screen within view while roasting.
- **No Bean Stock / Inventory Management**: Tracks bean varieties and roast weights per session, not remaining green coffee bag weight.
- **No Cloud Sync**: Backups are manual local JSON exports via Android SAF; store exported backup files in your own off-device backup location if desired.
- **Single Active Session**: Only one roast session can be prepared or active at a time; backup export/restore menu actions are disabled while a roast is running.

---

## 🔒 Privacy & Permissions

- **Zero Network Access**: `android.permission.INTERNET` and `ACCESS_NETWORK_STATE` are **not** requested. Data never leaves your device unless you explicitly export a JSON backup file.
- **Zero Telemetry**: No analytics SDKs, crash reporters, ad libraries, or background network workers.
- **Declared Manifest Permissions**:
  - `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE`: Keeps the live monotonic roast timer and silent ongoing status notification active if you briefly switch apps or lock the device during a roast.
  - `POST_NOTIFICATIONS`: Displays the ongoing silent active-roast status notification on Android 13+.
  - `WAKE_LOCK`: Supports keeping the session timer and display active during a roast.

---

## 🛠️ Building from Source

### Prerequisites
- **JDK**: Java 25 (bundled with Android Studio as `jbr`, or auto-downloaded by Gradle's daemon JVM toolchain via `gradle/gradle-daemon-jvm.properties`; set `JAVA_HOME` to your Android Studio `jbr` directory for CLI builds)
- **Android SDK**: API Level 37 (`minSdk = 26`, `targetSdk = 37`)
- **Gradle**: Uses the included Gradle Wrapper (`./gradlew`)

### Common Gradle Commands

```bash
# 1. Clone the repository
git clone https://github.com/verlhum/TheCoffeeRoaster.git
cd TheCoffeeRoaster

# 2. Run the complete unit & Robolectric test suite
./gradlew testDebugUnitTest

# 3. Build a debug APK
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# 4. Build an unsigned release APK
./gradlew :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release-unsigned.apk
```

### Generating & Signing a Release APK (Without Committing Keys)

Never store keystores or passwords inside the repository. Keep your `.jks` keystore outside the project tree (for example, `~/keys/coffeeroaster-release.jks`):

1. **Create an upload/release keystore once** (outside the repository):
   ```bash
   mkdir -p ~/keys
   keytool -genkeypair -v \
     -keystore ~/keys/coffeeroaster-release.jks \
     -keyalg RSA -keysize 4096 -validity 10000 \
     -alias coffeeroaster
   ```
2. **Build, align, and sign the release APK via Android SDK `build-tools`** (or via Android Studio **Build → Generate Signed App Bundle or APK**):
   ```bash
   ./gradlew :app:assembleRelease

   zipalign -v -p 4 \
     app/build/outputs/apk/release/app-release-unsigned.apk \
     app/build/outputs/apk/release/app-release-aligned.apk

   apksigner sign \
     --ks ~/keys/coffeeroaster-release.jks \
     --ks-key-alias coffeeroaster \
     --out TheCoffeeRoaster-v1.1.0.apk \
     app/build/outputs/apk/release/app-release-aligned.apk

   apksigner verify --verbose --print-certs TheCoffeeRoaster-v1.1.0.apk
   sha256sum TheCoffeeRoaster-v1.1.0.apk > TheCoffeeRoaster-v1.1.0.apk.sha256
   ```

---

## 🤝 Contributing

Contributions, bug reports, and documentation improvements are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before submitting a pull request.

---

## 📜 License & Third-Party Notices

Original application source code and custom coffee-themed artwork are released under the [MIT License](LICENSE). Copyright (c) 2026 verlhum and The Coffee Roaster Contributors.

Third-party open-source runtime dependencies and redistribution notices (Apache License 2.0 and BSD 3-Clause) are documented in [NOTICE](NOTICE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) (and packaged at `META-INF/THIRD_PARTY_NOTICES.txt` inside APK builds).
