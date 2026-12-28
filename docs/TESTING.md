# Testing strategy

The 0.5.0 release was checked with domain tests, Room migration and persistence tests, Robolectric UI tests, lint and signed APK verification. Device checks and their limits are recorded per task in [PLAN](../PLAN.md); see the [release record](RELEASES.md#050-release-record) for upgrade and published-asset verification.

## Required layers

`OfflineManifestTest` reads AGP's merged **application** manifest (the unit-test harness manifest is a different file), checking updater Internet permission and the explicit cleartext prohibition. Navigation tests run offline with a failing release source. `UpdateChecksTest` exercises stable selection by installed code, malformed metadata, server backoff, manual retry, persisted interval and opt-out without network access. See M0.16 in the [plan](../PLAN.md) for the completed 0.3.1 → 0.4.0 device checks and [Releases](RELEASES.md) for the procedure.

`ApkDownloadTest` uses offline streams and archive identity fixtures to test bounded transfers, cancellation, cleanup, digest and identity mismatches. Actual platform parsing and installation of a newer same-key release are part of device acceptance.

`UpdateInstallTest` checks the install decision after permission denial or retry, active-workout deferral, same/lower code refusal and the read-only content URI used by the confirmation intent. The real system dialogs and preservation of user data are device checks in M0.16.

`InstallControlsTest` holds a fixture stream at one of three bytes, checks the percentage, scrolls to Cancel and waits for the cancelling UI before releasing the reader. It then retries offline and verifies that Install becomes available after success. English and Ukrainian runs also render installed/latest versions and notes in system, light and dark themes. A timeout names the missing text in the Gradle test log.

`immediateFailureLeavesRetryAvailable` uses an unconfined fixture dispatcher to force a download failure before the click handler returns. The controls must show the failure and accept a successful retry without a stale active job.

`./gradlew :app:testDebugUnitTest` also runs a Compose navigation smoke test on Robolectric API 30, opening each destination and using Back. This local Android simulation does not replace emulator/phone acceptance.

The settings regression test selects dark mode and Ukrainian, recreates the Activity, then closes and launches it without saved Activity state. It verifies the selected controls and localized content at both boundaries. Verify actual system language integration and rendered contrast on devices.

| Layer | Where | Examples |
|---|---|---|
| JVM unit | domain/src/test and app/data local test source sets | validation, program expansion, time transitions, statistics, presentation state |
| Database/integration | data instrumented tests or compatible local test runtime | Room constraints, ordering, transactions, migration, persistence, backup |
| Compose UI | app/src/androidTest | navigate, edit program, player controls, labels, locale/theme |
| Manual/device | Windows emulator and physical Android phone | screen lock, background, notifications, audio cues, lifecycle, real install and offline behavior |

Use JUnit and compatible AndroidX test libraries, coroutine test utilities, Compose testing and Room test helpers as applicable. Select exact versions with toolchain. No sleeps in deterministic unit tests: fake injected clock, explicit scheduler/action and controlled dispatcher. Compare meaningful state/outputs, not implementation details.

## State machine test matrix

`BackgroundWorkoutTest` is an instrumented test for a dedicated test build. It launches a synthetic program without saving it, sends the notification's real pause/resume/skip intents, switches the screen off, observes the timed transition and verifies notification removal. On devices that restrict simulated power keys, press the physical power button when **Timer test** appears. Run `adb shell am instrument -w -e class dev.saviola.personalworkout.training.BackgroundWorkoutTest <test-package>/androidx.test.runner.AndroidJUnitRunner` after installing matching app and test APKs. The test wakes the display at the end where permitted. Audible/tactile delivery requires a separate human check.

The M1.6 phone installation uses `dev.saviola.personalworkout.testbuild` (“Personal Workout (Test)”) and runner package `dev.saviola.personalworkout.testbuild.test`. For subsequent phone checks, update this separate package with the same debug signer to retain test programs. The regular `:app:assembleDebug` uses the stable package ID; it is not the side-by-side APK.

`OfflineWorkoutTest` runs in the side-by-side installation. Confirm airplane mode and disabled Wi-Fi, and finish any existing test workout first. With `adb` pointing to the Windows executable, run the following against the phone (use `-e` for an emulator). Each instrumentation invocation must report `OK (1 test)`. The synthetic session records remain in the test app's history.

```bash
pkg=dev.saviola.personalworkout.testbuild
runner=$pkg.test/androidx.test.runner.AndroidJUnitRunner
suite=dev.saviola.personalworkout.training.OfflineWorkoutTest
"$adb" -d shell am instrument -w -e class "$suite#timedRepsAndCancellation" "$runner"
for outcome in resume interrupt; do
  "$adb" -d shell am instrument -w -e class "$suite#coldRecovery" -e recovery prepare "$runner"
  "$adb" -d shell am force-stop "$pkg"
  "$adb" -d shell am instrument -w -e class "$suite#coldRecovery" -e recovery "$outcome" "$runner"
done
```

With the screen unlocked, run `adb shell am instrument -w -e class dev.saviola.personalworkout.OfflineEditorTest <test-package>/androidx.test.runner.AndroidJUnitRunner`. It creates, reorders and reopens a synthetic mixed program through Compose, then removes that program. A second test exercises English/Ukrainian and all three theme controls, verifies selection after Activity recreation and restores the test app's appearance preferences on the API 30 acceptance devices. Manual large-font, screen-reader and contrast checks remain separate.

- Start valid plan; reject empty/invalid, duration overflow, and excessive expansion.
- Preparation: before deadline, exact boundary, after deadline, zero seconds.
- Timed work: transitions at boundary, delayed ticks, multiple deadlines, final exercise without final rest.
- Rep work: time never auto-completes target; manual actual reps/weight confirmation, optional values, repeated/late confirmation and skip.
- Repeated exercises have distinct step IDs; multiple sets/rounds with correct order/rest; zero rest skips phase.
- Pause in preparation/work/rest/manual mode; resume after delay; paused time excluded. Repeated and stale actions harmless.
- Skip timed/rep/rest; cancelled session status; stop confirmation; finalization emitted once; no phantom completed rep/work records.
- Clock changes, lifecycle/UI recreation and valid monotonic continuation; persisted checkpoint and ambiguous reboot/process loss recovery without inventing performed work. No stale cue bursts.
- Effects and state are consistent: cues only when appropriate, persisted steps, notification command ordering, cancellation/cleanup.

## Persistence and progress

`./gradlew :data:testDebugUnitTest` exercises a disk-backed Room database on Robolectric API 30: save/reorder/reopen, missing exercises and unsupported modes, atomic rollback, repeated entries and history survival after edits/deletion. Schema v1 is tracked under `data/schemas`.

`ExerciseImagesTest` checks decoding a valid PNG, reading the private copy after source access is lost, removal, and rejection of invalid and oversized files. `LocalWorkoutsTest` checks archived-entry edits, rejection of new archived references and protection of in-use modes. `NavigationTest.savesRenamesAndArchivesCustomExercise` uses the library UI, recreates the Activity, archives an exercise and completes a saved workout that still references it.

- `ProgramDraftTest` checks invalid fields, expanded set limits, empty drafts, comma-decimal weight and independent copy IDs. `NavigationTest.savesAndReopensAnEditedProgram` creates a rep entry in Compose and reopens it after Activity recreation. `LocalWorkoutsTest` creates a database from the exported v1 schema, opens it through the production migration and checks that edits and moves retain the expected order after reopening.
- `WorkoutEngineTest` recovers timed work against both a reset clock and a much later clock. `LocalWorkoutsTest` reopens a checkpoint and its saved set, forces a final-step constraint failure, then retries finalization twice and checks the sole historical record. `NavigationTest.playsMixedProgramAndRetainsPauseOnRecreation` checks actual reps, a skipped set and completed/cancelled log entries through normal player controls.
- For a device recovery check, use a dedicated test package and synthetic program. Complete a timed set and reach a manual set, run `adb shell am force-stop <test-package>`, then reopen the app. Resume and confirm the reps; repeat choosing **Finish as interrupted** instead. Check one final record per start, with only the timed set in the interrupted record. Force-stop is deliberate here; the player should not restart its service without a new user action.
- Immutable history after program edits/deletion or custom exercise archival; multiple sessions on same date, date boundary/timezone handling.
- Migration from each supported schema path (seed old records, migrate, verify preserved values; no destructive fallback).
- Statistics: target versus actual, missing data, skipped/cancelled sessions, optional weights, unit labels and durations.
- Backup: empty/populated round trip, custom media, unsupported version, truncated/corrupted input, invalid paths/size limits, duplicate IDs and rollback; no partial destructive import.

## Prototype manual acceptance checklist (run on both emulator and phone)

For session history, `NavigationTest.historyFiltersOriginalDatesAndShowsSnapshotsAfterProgramDeletion` combines date/program/outcome filters, reopens details across recreation and checks actual results after rename/deletion. `LocalWorkoutsTest` covers v3 → v4 history preservation and final rest persistence; `WorkoutEngineTest` verifies observed rest when skipped, interrupted, cancelled and crossed in a delayed tick.

Record actual date, OS/API, app build identity, steps and result for each applicable test.
- Fresh install; launch and browse seeded offline library with missing-media fallback.
- Create, reorder and save a mixed timed/rep program; restart and validate persistence; run it to completion and confirm actual reps.
- Sound/vibration on/off; notification permission granted/denied where applicable. Pause, resume, skip, cancel via relevant UI/notification.
- Lock screen and background during active timed work; compare elapsed time and signal timing with reference stopwatch; resume without doubled steps. Set explicit tolerance after measuring; no claim of real-time guarantees. Test large delayed tick and manual rep wait.
- Rotate/recreate screen, remove UI from recents and simulate process loss using a documented safe method. Distinguish force-stop/reboot from ordinary background. Recovery should match supported behavior.
- Airplane mode (Wi-Fi and cellular unavailable): app launch, catalog, program creation, session and history work with no runtime network dependency.
- Change Ukrainian/English and system/light/dark; large font, small screen, screen reader labels and contrast; restart retains preferences.
- Upgrade over earlier debug build with same signature when applicable; user data preserved.
- M2: history/calendar, backup/restore, import image, invalid selected file and denied permissions.

## Gates for each PLAN task

1. Relevant unit/integration checks pass; applicable code builds and lint has no new blocking issues. Run a focused check plus full relevant suites when behavior changes.
2. Device-required items cannot pass without real execution. Use Windows emulator/physical workflow in DEVELOPMENT.md; report not run and leave task unchecked if required device unavailable.
3. Verify diff and generated files; no ignored local paths or personal data. Document tests added, commands, pass/fail/not run and remaining limitations in the PLAN task note. Do not invent coverage percentages or require arbitrary coverage targets.
4. Before accepting a milestone, run all available automated tests and manual acceptance appropriate to scope on both device types. For optional/deferred tasks, specify acceptance before coding.
5. CI can run Linux wrapper build, lint and JVM tests after setup (no compulsory provider; do not create externally hosted pipelines without approval). Connected tests remain a separate gate.
