# Architecture

Status: `:app` wires app-scoped repositories, top-level navigation and the shared `:core:designsystem` theme. `:domain` is plain Kotlin/JVM and owns immutable models and repository contracts; `:data` implements them with Room and DataStore. Only app depends on the design system; data depends on domain and neither depends on app.

## Principles

Native Kotlin, Compose UI and one local source of truth. Favor modular feature packages with a few Gradle modules rather than a single tightly coupled application or a module for every screen. Dependency direction is explicit and acyclic. Start small; add modules only when boundaries, testability or build isolation justify them.

## Initial module boundaries

- `:app`: Android entry Activity, navigation host, composition root, UI feature packages (programs, exercises, training, history, settings), shared Compose design system. App wires interfaces to implementations.
- `:domain`: plain Kotlin/JVM models, repository contracts, validation, program expansion, workout state machine and statistics rules. No Android framework, Compose or Room imports. Use Kotlin coroutines/Flow only as needed.
- `:data`: Android library implementing domain repositories via Room, DataStore and app-private media storage. No dependency on app or UI.
- Possible later modules: `:core:designsystem`, `:core:media`, `:feature:training`, `:feature:programs`, etc. Do not create empty modules. Features depend on contracts rather than other features; navigation passes stable IDs, not mutable entities.

Dependency direction: app -> domain; app -> data; data -> domain. Domain depends on neither. Prefer constructor injection and explicit wiring initially; introduce a DI framework only if justified and recorded. Version catalog and Gradle wrapper pinned at setup; avoid dynamic versions.

## UI and storage

Implemented appearance preferences: `AppearanceSettings` uses Preferences DataStore for theme and pre-Android-13 language. Android 13+ stores language in the framework. The Activity connects lifecycle-aware preference observation, AppCompat locale application and theme selection to the UI; radio controls receive state and callbacks.

Compose screens render immutable UiState and dispatch actions to ViewModels/state holders. State flows one way. Repositories expose reactive local data where useful. ViewModels own screen state, not active training clock or platform context. Lifecycle-aware collection; transient events/effects not saved as durable truth. Keep Android platform details behind small adapters where testing benefits.

Room stores structured data; DataStore stores small preferences (locale policy as appropriate, theme, cues). App-private files store imported media; bundled images in local resources/assets. A media reference identifies local resource/file and kind (still initially, later animated/video), with stable fallback. No runtime network loader. Use a small renderer API; do not prebuild a video subsystem.

## Logical data model

- ExerciseDefinition: stable ID (bundled/custom namespace), display metadata (localization keys for built-ins, user text for custom), category/equipment, supported modes, media refs, archived flag.
- Program: ID, name, preparation seconds, rounds, creation/update instants.
- ProgramEntry: ID, program ID, stable order, exercise ID, mode, target duration or reps, sets, rest seconds, optional target weight and note. Explicit validation; use transaction for reorder.
- Session: unique ID, immutable program snapshot/version, planned/actual start and end instants, original local date and zone, status, total active/work/rest/paused durations as defined. Historical display snapshots must not rely on mutable program names.
- SessionStep: stable identity within session, order/round/set, exercise name/target snapshot, actual completion status, actual duration/reps/weight and timestamps; nullable values when not recorded.
- ActiveCheckpoint: session ID, phase/step index, observed elapsed duration, pause state and revision. Monotonic anchors are process-local. Keep a single active session; transactions for checkpoint/finalize. Idempotent updates with unique session and step keys.

### Implemented schema v1

The [exported Room schema](../data/schemas/dev.saviola.personalworkout.data.WorkoutDatabase/1.json) gives exact columns, nullability, keys and indices. `exercises` stores namespaced IDs, metadata, supported modes, optional local media and archive flag. `programs` owns `entries` by cascading foreign key; each entry references an exercise with restricted deletion. Entry ID is globally unique; `(programId, position)` is unique. Saving a program validates modes and replaces its ordered entries in one transaction. Repeated exercises use distinct entry IDs. Target is seconds or reps according to mode; note and kg may be absent.

`sessions` and `performed_steps` are insert-only snapshots independent of the mutable catalog. Each v1 record stores its status, original zone/date and timestamps, program ID/name and ordered performed-step targets/outcomes. Actual reps and kg are nullable. Steps depend only on session ID. A failed insert rolls back the complete record. Appearance preferences retain their original DataStore file and keys.

### Program editing and schema v2

The constructor keeps unsaved input in an Activity-scoped editor ViewModel across tab switches and configuration changes. Save converts it to validated domain objects before replacing the program transactionally. Copying assigns new IDs to the program and each entry. The v1 → v2 migration adds a program position, preserving the old list order (last update descending, then ID). On Pulse builds new programs append; edits retain position. Existing rows keep their order. Moving a program swaps adjacent positions in one transaction. Entry order and historical records are unchanged.

### Pulse screen data

Home and My programs use the same ordered `WorkoutProgram` snapshots: Room reads program positions and ordered entries together, keyed by stable program and entry IDs. Built-in exercise labels, cues and media resolve through `CatalogItem` by exercise ID. Personal exercise text and media come from `ExerciseDefinition`; neither source requires reference/demo data. Catalog and picker filters are independent. Builder and program selection share the Activity-owned `ProgramEditorState`; only Save/Update changes the repository. Session and performed-step snapshots remain the source for history and statistics, independent of edits to the catalog or program.

Estimated plan seconds use four seconds per repetition or the timed target, plus configured rests between sets only. Existing sets, rounds and per-entry rest are included, with no preparation or final rest. Builder and cards round up to minutes, preview shows minutes:seconds. Estimates do not represent measured work in history.

### Personal exercises and media

Custom exercises reuse the existing exercise rows. Their text is user-authored rather than a resource key. Program saves validate archived references against the program’s previously saved entry IDs in the same transaction. Exercise edits check the originally loaded definition and the modes used in saved entries before updating. The system document picker supplies a temporary local content URI. `ExerciseImages` validates JPEG/PNG content (8 MiB input, up to 16384 pixels per side), downsamples it for display and saves a private PNG under a generated filename. Replacing or removing an image changes the database reference before unlinking the old file. Missing media uses the bundled fallback.

On develop, GIF and WebP imports retain the source bytes, including all frames. Before copying, the importer checks the 1024-pixel canvas limit, frame bounds, palettes, compressed pixel counts, trailer and decoded poster. For WebP, it checks RIFF chunk lengths and decodes bounded ANMF frame payloads individually, validating later frames as well as the poster. Validation does not retain decoded frames. Editing personal exercise metadata preserves its original image. Both kinds of exercise use the same replacement editor: preview reads a validated cache file, and Save copies it under a fresh private key before checking the expected override and updating Room transactionally. A stale save or failed transaction removes the new file. Success removes the draft and unlinks the previous override only if no artwork reference needs it. A later pick sweeps abandoned draft files older than seven days.

The same transaction checks the replacement against export limits using the projected manifest, each distinct referenced file size and the actual encoded record size (counted without retaining another byte buffer). Over-budget saves roll back and keep the draft available for a different choice.

### Recovery and schema v3

The additive Room 2 → 3 migration introduces one active checkpoint, ordered entry snapshots with exercise names, and staged performed steps. Starting a session captures the original time zone. Each transition commits the new player state together with its performed steps before the player publishes it. During ticks, elapsed time is also checkpointed every five observed seconds. Finalization writes the session and its ordered steps and clears all active rows in one transaction; repeating the terminal write uses the existing session ID.

Every cold recovery starts paused, including after reboot or force-stop. No clock anchor crosses process boundaries: only the last committed progress is restored. Time since that save is discarded. The user may explicitly resume or finish as interrupted.

Room 5 → 6 adds a nullable duration override to the active checkpoint. Extending a rest commits its new duration without changing elapsed time or the program snapshot. Legacy checkpoints use the configured rest; entering another phase clears the override.

### Session history and schema v4

History filters session headers by the original local date, program ID and outcome, and reads performed steps by session ID only when opening details. Names, set positions, targets and actuals come from the recorded snapshots; deleted programs remain filterable. New steps store observed rest following that set, excluding pauses. The engine reports when rest ends (including skip, cancel or interruption), and the checkpoint transaction updates the corresponding staged step before finalization. Room’s 3 → 4 migration adds nullable rest milliseconds to staged and historical steps; old missing measurements remain unknown.

### Bundled program installation (schema v5)

The additive 4 → 5 migration adds a table of installed template IDs. The first catalog load inserts each reviewed template, its entries and its marker in one transaction. While both timestamps are zero, catalog loads refresh the title in the current app language and apply revised entries, preserving the program's position. Saving through the editor sets the update timestamp. Subsequent loads do not overwrite a personal edit or recreate a deleted program. Program source JSON supplies localized Android strings; its checked-in JPEGs are packaged as offline drawables for details and the player. Personal image files remain independent of bundled resources.

### Catalog retirement (schema v7)

Room 6 → 7 retires the 44 pre-submission built-in IDs and programs using those exercises. The migration explicitly removes the affected programs' entries before deleting the programs and exercises, since foreign-key cascades may not yet be enabled during upgrade. It does not delete historical snapshots, custom exercise records or their media. The installed-template markers and current catalog (including the archived unsided row) are independent of the retired IDs.

### Local workout backups

Settings uses the system document picker in local-only mode. The ZIP contains `records.bin` (PWBK magic, format version, length-prefixed UTF-8 fields and ordered records) and one `images/<UUID>` with a `.png`, `.gif` or `.webp` extension per distinct referenced file. Built-in definitions come from the installed catalog; historical exercise snapshots remain independent. App preferences and active checkpoints are outside this format.

Room v8 adds a nullable historical `plannedSets` from the active program snapshot and an independent `artwork_overrides` table keyed by stable exercise ID. Existing custom `media` keys stay in place as originals. Reseeding bundled definitions does not delete overrides. Backup format 2 stores the plan count (0 means unknown) after each session's record version, then appends a counted manifest of `(exerciseId, fileKey, mimeType)` overrides after the sessions. The MIME type must match the filename and validated file content. Original and override references share the same validated file set, bounded to 8 MiB per file and 32 MiB total including records. Restore remaps both to fresh private keys and replaces the manifest transactionally. The v1 reader retains its original layout, has no overrides and leaves historical plan counts unknown.

Preview checks archive paths, CRCs, sizes, image decoding, field types, IDs and references without changing user data. Limits are 33 MiB on disk, 32 MiB expanded, 8 MiB per image or record stream, 1024 images and 100,000 records including entries and steps. Confirmation uses the validated preview rather than reopening the document. Images receive fresh private filenames before a single Room transaction replaces workout data. Failed replacement removes the new files; old images are removed only after commit. An active checkpoint prevents replacement.

## Workout execution

Room v9 adds `active_replacements` to the single active session. The first set index identifies one entry in one round of the fixed execution order. Each row stores the replacement ID, name, mode and target in the same transaction as the revised checkpoint. Recovery reapplies those rows after expanding the base snapshot. Finishing clears them with the checkpoint. Neither the saved program nor the backup format changes.

`ExecutionPlan` snapshots ordered sets in the domain module. Each `WorkoutEngine` accepts a monotonic millisecond clock and revision-tagged actions; a tick reconciles elapsed time before an action may affect its displayed phase. It returns step, cue and terminal effects and has no platform dependencies, scheduler or storage. App-scoped `TrainingState` retains the engine and supplies `SystemClock.elapsedRealtime`. The installer receives workout activity from the same holder.

One authoritative coordinator owns the domain state machine. Domain inputs include immutable execution plan, externally injected monotonic elapsed time, and actions (start, pause, resume, tick, confirm reps, skip, cancel, recovery). Outputs include state and explicit side-effect intents (cue, persist, notify, finalize). Serialize actions; guard stale and repeated commands using phase/step identity. Separate pure transition function from effects and platform scheduling.

States: Idle, Preparing, TimedWork, RepWork, Resting, Paused(previous phase + remaining), Completed, Cancelled, Interrupted. Expand sets and rounds deterministically at start; omit zero-duration rests and final rest. Manual reps never auto-complete. Time phase deadlines use elapsed monotonic clock, not decrementing UI counter or wall clock. UI derives remaining time from current state. On ordinary delayed ticks during an uninterrupted valid session, reconcile elapsed time with boundaries, suppress stale cues, stop at manual-rep boundary; do not infer completed reps. On unexpected process loss, reboot or invalid anchor, recover a safe paused checkpoint and request user decision rather than accounting for unobserved work. Store performed outcomes before advancing when necessary for reliable recovery.

The visible Start action starts a non-exported, non-sticky foreground service. On API 34+ it declares the [special-use type](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use) for sensor-free workout timing. Notification commands contain the session ID and phase revision; controls and ticks run on the main thread. Only timed phases hold a bounded partial wake lock. While paused or waiting for reps the service waits for input without scheduled ticks. The training coordinator samples the engine’s remaining time after each dispatch and remembers the last signalled second per phase and set. A work boundary takes precedence over a coincident countdown tick. Tones request transient audio focus and release it after playback; vibration and sound can be switched off independently. If service startup is refused, the player offers on-screen timing. Denying [notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission) leaves in-app controls available. Force-stop does not continue timing.

Workout narration follows committed player transitions in the application-scoped training coordinator so UI recreation does not restart speech. Timed phases synthesize the current prompt with the installed offline voice into a temporary private clip. Once the player is prepared, its audio duration plus an output margin must fit before the monotonic countdown deadline. Late synthesis therefore skips the whole phrase. Phase changes and pauses discard obsolete clips. Manual sets and terminal prompts have no countdown deadline and use direct TTS. Completion speech can finish after the foreground service stops.

## Optional updater

The `app` updates package checks a configurable GitHub repository's latest stable release and bounded `release.json`, comparing the published code with the installed build. The application owns one check coordinator. Activity startup schedules an I/O check without waiting; only Settings displays results. The coordinator serializes checks, reads private preferences (automatic, daily/weekly interval, last attempt and rate-limit deadline) and exposes immutable state. Manual checks bypass the interval but respect server backoff. Neither `:domain` nor workout storage depends on it.

The app-scoped APK downloader streams into private cache on an I/O dispatcher. Metadata and APK requests share HTTPS origin and redirect checks. The downloader enforces the published byte count and SHA-256 before asking Android to inspect the package, version code and current signer set. Only a higher-code APK signed by the installed app's signer(s) is promoted by atomic rename. Settings offers installation on a separate tap. A non-exported FileProvider grants the system installer temporary read access to the specific verified APK. Returning from unknown-source settings never launches installation automatically. The install gate receives active-workout state from `TrainingState` and defers installation during an ongoing session.

## Extensibility

Add execution modes by extending validated domain model and engine tests; add presentation or media variants without changing timer rules. Keep statistics as pure calculations over immutable confirmed history. Add localization via resources and theme via semantic design tokens, not duplicate screens. No network abstraction until a network feature is actually approved.
