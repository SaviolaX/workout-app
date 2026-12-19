# Implementation plan

Status: debug project builds in WSL. Each checkbox is one commit boundary, including any corresponding tests, documentation and verification note. See [AGENTS.md](AGENTS.md).

Work in order unless explicitly agreed otherwise. An item is complete only when its stated acceptance criteria and relevant [testing gates](docs/TESTING.md) pass. Record actual checks, device/API if relevant, and limitations beneath the task. If blocked, add a BLOCKED note and leave it unchecked. No placeholder functionality counts as complete.

## M0 — Environment and foundation

- [x] **M0.1 — Inspect WSL and establish a reproducible toolchain.** Inventory OS, architecture, storage, Git, Java, network and Windows interoperability; choose compatible stable JDK/AGP/Gradle/Kotlin/SDK versions using official sources. Install missing Linux-side tools with permission where needed; record exact versions, paths, commands, checks and manual Windows steps. Verify JDK, SDK tools and platform packages. Set Git identity locally if user supplies it.
  - Verified JDK, SDK packages and Linux tooling on WSL2; exact checks in [Development](docs/DEVELOPMENT.md#verified-environment-record). Build, lint, JVM and device tests not run: no project yet.
- [x] **M0.2 — Bootstrap native Android project.** Create minimal app with Gradle wrapper, version catalog, appropriate SDK levels, debug variant, ignore rules and CI-friendly checks. Confirm application ID with user before committing it as permanent. Build debug APK and run lint and initial local tests in WSL; document commands.
  - `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` passed (1 test; lint 0 errors, 8 warnings). Initial lint caught an API 29-only theme; replaced with API 26-compatible day/night resources. `aapt2 dump badging` verified approved ID, min 26 and target 36. APK not yet launched.
- [x] **M0.3 — Establish architecture and navigation.** Add small module structure and composition root; navigation destinations for programs, exercise library, history and settings. Verify dependency direction and initial navigation tests. No empty feature modules required.
  - `./gradlew projects :app:assembleDebug :app:testDebugUnitTest lintDebug` passed (2 tests; navigation exercised on Robolectric API 30). `:app:dependencies` and `:core:designsystem:dependencies` with `--configuration debugRuntimeClasspath` confirmed only app → design system. No device execution yet.
- [x] **M0.4 — Establish localization and theme.** English/Ukrainian resources, default/system/light/dark tokens, accessible components, persisted theme and language preferences. Verify resource coverage and theme/language changes, including restart.
  - `./gradlew :app:assembleDebug :app:testDebugUnitTest lintDebug` passed (3 tests, app lint 0 errors). Robolectric API 30 verified English → Ukrainian, dark selection after recreation and fresh Activity launch with the in-memory locale cleared. XML key comparison matched all 18 English/Ukrainian strings. Real-device appearance and accessibility checks remain pending.
- [x] **M0.5 — Verify Windows emulator workflow.** User launches emulator in Windows if needed; install WSL-produced APK via Windows ADB or verified device bridge. App launches, navigation works, documented reproducible commands and device/API evidence.
  - Windows Emulator 37.3.10, WHPX, AOSP x86_64 Android 11/API 30. `adb -e install -r` succeeded using the WSL APK directly; `am start -W` reported a successful cold launch. UI Automator dumps verified Programs → Exercises → History → Settings and Back to Programs. See [Development](docs/DEVELOPMENT.md#windows-emulator-verification).
- [x] **M0.6 — Verify physical-device workflow.** User approves debugging on phone; install and launch same debug APK via Windows ADB (or a verified WSL route). Record device/API and checks without personal identifiers. Keep unchecked if device is unavailable.
  - Android 11 / API 30 phone: after owner enabled USB installation, Windows `adb -d install -r` returned `Success` for the same APK used in M0.5. `am start -W` reported `Status: ok`, `LaunchState: COLD`, and `pidof` confirmed the running app. Installation and launch only; workout acceptance is a later gate.

## Foundation extension — before further core development

- [x] **M0.7 — Git branching and release policy.** Inspect local and remote history, preserve the verified development tip on a published tracking branch, and document synchronization, task pushes, release approval and protection rules.
  - `git fetch origin` and `git ls-remote --symref origin` confirmed an initially empty remote; `git push -u origin develop` and `git ls-remote --heads origin develop` verified the existing M1.2 history on GitHub. Original local master retained. Public repository, no rulesets or main branch at inspection. Server protection requires separate owner approval; agent policy applies in the meantime. No Android behavior changed.

The gates below run in order; each depends on the preceding gate. M1.3 resumes after M0.16. Earlier completed tasks and their historical test evidence stand.

- [x] **M0.8 — Identity and versioning.** Preserve package identity, centralize SemVer and increasing build code; inspect merged debug/release APK metadata and test invalid versions.
  - `./gradlew :app:assembleDebug :app:assembleRelease testDebugUnitTest lintDebug` passed. `aapt2 dump badging` verified unchanged ID, code 2 (previously 1), debug `0.1.0-dev` and unsigned release `0.1.0`. `./gradlew :app:help` separately rejected `-PworkoutVersionName=01.0.0` and `-PworkoutVersionCode=1`. No install or release.
- [x] **M0.9 — Release signing.** Use owner-controlled persistent credentials outside Git, document recovery, verify APK signer and agree on the transition from debug to release.
  - `./gradlew :app:assembleDebug testDebugUnitTest lintDebug` and `WORKOUT_SIGNING_DIR=… ./gradlew --no-daemon --no-configuration-cache :app:assembleRelease` passed. `apksigner verify --verbose --print-certs` verified distinct release and debug signers. The owner chose a manual clean first release install rather than an in-place debug migration; the installed debug signer was not inspected (`adb -d get-state`: no device). No uninstall, secret upload or publication performed. Release-to-release preservation on the phone remains required in M0.16.
- [ ] **M0.10 — Continuous integration.** Wrapper validation, compatible SDK/JDK, cached build, tests, lint and debug artifact. Verify a development push run and required PR check configuration.
- [ ] **M0.11 — Release publishing.** Gate signed publishing on owner approval, reviewed main commit and consistent tag/version; generate checksum, metadata and notes. Exercise validation and refusal paths without publishing an unauthorized release.
- [ ] **M0.12 — Update discovery.** Configurable stable release source, interval and startup/manual checks independent of workout operation; test offline, rate limits, malformed responses and draft/prerelease filtering.
- [ ] **M0.13 — Download and verification.** Restrict HTTPS origins, sizes and redirects, verify digest, package, higher code and trusted signer; test interrupted, cancelled, corrupt and incompatible downloads and cleanup.
- [ ] **M0.14 — Installation flow.** Use private files and Android confirmation, defer during workouts, request permission only upon install; verify denial, retry, cancellation and no downgrade.
- [ ] **M0.15 — Localized update controls.** Settings shows current/latest versions, notes, progress, manual check, retry/cancel and persisted automatic check preferences. Test state transitions, preference restart, both locales and all themes.
- [ ] **M0.16 — End-to-end update acceptance.** Use two same-key signed builds and controlled distribution on Windows emulator and Xiaomi Mi 9T. Verify discovery through confirmed install, user data/settings preservation, migrations if applicable, and offline operation after success and failure. Record actual results before resuming M1.3.

## M1 — Local workout prototype

- [x] **M1.1 — Define domain models and persistence.** Implement exercise definitions, workout programs, ordered entries, settings and versioned session records; repository interfaces and Room implementation. Test ordering, persistence across restart, constraints and schema export.
  - `./gradlew :app:assembleDebug testDebugUnitTest lintDebug` passed (3 app and 2 disk-backed Room tests). Verified reorder/reopen, rollback and immutable history; Room exported v1 under `data/schemas`. Settings retain the existing DataStore keys. No new physical-device test for this storage-only change.
- [x] **M1.2 — Offline exercise library.** Provide 15–20 bilingual definitions, instructions, category/equipment filters, supported modes, search and details. Use one neutral local image for all exercises while testing logic; defer exercise-specific artwork.
  - 15 definitions. `./gradlew :app:assembleDebug testDebugUnitTest lintDebug` passed (6 tests). Verified offline squat instructions on API 30 emulator after updating over the earlier catalog. APK inspection found only `exercise_placeholder.xml` among exercise assets.
- [ ] **M1.3 — Program constructor.** Create, rename, duplicate, reorder, edit and delete programs and entries; validate empty programs, timer duration, rep targets, sets, rest and preparation. Include a simple repeat/round count if supported by agreed requirements. Test validation, editing and persistence.
- [ ] **M1.4 — Pure workout state machine.** Compile a program into an immutable execution sequence; prepare, timed work, manual repetitions, rest, pause/resume, skip, complete and cancel; implement injected monotonic time and explicit effects. Provide deterministic tests for every transition, boundaries, rounds, duplicates and long delays. No Android dependencies in execution rules.
- [ ] **M1.5 — Workout player UI.** Display current image, exercise name, progress, large timer or rep target, set/round, next exercise, pause/resume/skip/manual completion and stop confirmation. Bind to engine state; prevent duplicate actions. Test main flow and configuration recreation.
- [ ] **M1.6 — Signals and background execution.** Add local audio cues, configurable vibration, notification controls and suitable foreground execution for user-started sessions. Verify target SDK restrictions, permissions, denied states, audio focus, screen lock and resume; no unsupported promises about force-stop. Test notification/UI action consistency and real timing on a device.
- [ ] **M1.7 — Session persistence and recovery.** Persist ongoing checkpoint and performed steps, recover after process interruption without duplicate completion; explicit handling of reboot/stale session, interrupted/cancelled sessions. Test recovery and atomic finalization. Retain a minimal completed-session log for M2.
- [ ] **M1.8 — Prototype acceptance.** Build APK in WSL; run required local and device suites; complete both timed and rep programs offline on emulator and physical phone; validate lock/background, cancellation, recovery, translations and themes. Record defects and fix blocking ones before checking this item.

## M2 — Personalization and progress

- [ ] **M2.1 — Custom exercises.** Create/edit/archive personal exercise definitions; import local image via system picker, copy to app-private storage, validate media and handle removal. Preserve references in historical snapshots. Test invalid or unavailable files.
- [ ] **M2.2 — Session history.** History list, date and program filters, session details including actual repetitions/time/sets, skipped steps and status. Test historical accuracy after program edits/deletion.
- [ ] **M2.3 — Calendar.** Monthly view and navigation, highlight dates containing sessions, open daily details. Define local-date/timezone handling; test month/year boundaries and multiple sessions.
- [ ] **M2.4 — Progress statistics.** Per-exercise history and trends; sessions, duration, actual sets/reps, optional recorded weight; distinguish targets from confirmed results; handle no data. Verify calculations with fixtures.
- [ ] **M2.5 — Local backup and restore.** Versioned user-selected export/import including programs, custom media and history; validate data, size and paths, preview and confirm replace behavior, transactional or rollback-capable import. No network. Test invalid archives, unsupported versions, backup round trip and restore failure.
- [ ] **M2.6 — Personal use acceptance.** Regression test full app on emulator and physical device, permission denial, offline use, backup round trip, accessibility and migrations. Document APK install/update and data preservation.

## M3 — Optional visual and convenience upgrades (deferred)

Begin only after M2 or explicit reprioritization. Decide scope/acceptance before implementation. Do not block prototype on these tasks.

- [ ] **M3.1 — Expanded exercise catalog.** Grow toward 100 reviewed exercise definitions with documented asset provenance; verify search and catalog integrity.
- [ ] **M3.2 — Animated exercise media.** Introduce local looped animation/video renderer without changing execution logic; support static fallback and lifecycle-aware playback. Verify size, performance and asset rights.
- [ ] **M3.3 — Offline voice cues.** Use installed offline TTS or bundled cues; fallback to sounds/text if locale/voice unavailable. Test with network disabled.
- [ ] **M3.4 — Additional program features and appearance.** Prioritize user-requested features (e.g. supersets, richer intervals, rest adjustments, accent palettes). Split into separate task entries before coding and define checks for each.
- [ ] **M3.5 — Release hardening.** Re-audit permissions, accessibility, performance, data retention, migration, license inventory and the foundation signing/update workflow; user owns signing key. Do not publish without explicit permission.
