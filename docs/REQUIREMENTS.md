# Product requirements

This specification covers both shipped and planned behavior. Version 0.5.0 includes the workout prototype, personal exercises, history and calendar. Progress statistics and local workout backup/restore are available on develop. See [PLAN](../PLAN.md) for individual acceptance checks and remaining tasks.

## Scope

Personal Workout is a native Android application for one user. It must create and run custom workouts and keep training data locally. All core functions and bundled media work in airplane mode, without accounts, server, ads, analytics or telemetry. Optional application updates are the only runtime network feature. Build-time dependency downloads are allowed. No medical or training recommendations are required.

## M1 — Minimum usable prototype

### Exercise library

- On develop, a clean install includes editable copies of reviewed, owner-submitted programs and their exercises. The library grows only as reviewed programs need exercises. Source folders and review criteria: [programs](../programs/).
- Fields: stable ID, name and instructions, category, equipment, movement/static type, supported execution modes and local media. Browse/search by localized name and filter by category/equipment.
- Use original or appropriately licensed local still images with a neutral fallback. Personal exercises can have the same name or movement as an existing exercise. Import chosen PNG/JPEG images into private storage; preserve them in local backups and never modify the source file.
- A personal exercise image must still work after the source moves or is deleted. Remove its previous private copy only after a successful replacement and only if no reference needs it. Cancelling or failing to save keeps the previous image.
- On develop, open an exercise, select **Change illustration**, choose a local JPEG, PNG, GIF or WebP, then save the preview. GIF and WebP files up to 1024 pixels per side and 8 MiB retain their frames through backup and restore. Animated illustrations loop in details, replacement preview and the active exercise. Use **Pause animation** independently of the workout; pausing the workout also stops motion. Lists show a still poster.

### Workout programs

- List, create, rename, duplicate, update and delete named programs; replace an entry’s exercise, reorder entries and add the same exercise multiple times independently.
- Each entry selects timed or manual repetition mode, sets (positive integer), duration in seconds or target reps (positive integer), per-entry rest (non-negative seconds), optional target weight in kg (non-negative), and optional notes. Program configuration includes preparation time and simple round count (default one).
- Initial proposed defaults: 10-second preparation, one set, 30-second timed work, 10 reps, 20-second rest. Editable at creation; no prescribed intensity. Define/document reasonable maximum values and total expanded sequence limit before persistence; prevent overflow and invalid start. Empty programs can be drafts but cannot start.
- No automatic rep detection. No supersets or bespoke interval scripting until explicitly scoped.

M1.1 persistence limits: preparation/rest 0–3600 seconds; sets and rounds 1–100; target 1–86400 seconds or reps; at most 10000 expanded work sets. Negative or non-finite weights are invalid. Drafts may contain no entries.

### Workout session

- Start from a valid saved program, snapshot its content and present an initial preparation countdown. Run ordered work/rest steps and repeat according to configured sets/rounds.
- Rest occurs between work steps when configured; no automatic rest after final work. Zero rest skips the rest phase. Preparation happens once per session by default. Do not assign an invented duration to rep-based work.
- During a running rest, each tap on +15 or −15 changes just that rest. Reducing the remaining time to zero starts the next work set immediately; only observed rest is recorded. Later sets and the saved program retain their original rest durations.
- Timed work ends automatically. Repetition work displays target and waits until explicit confirmation; allow entry of actual reps and optional actual weight. Default confirmed reps may equal target but are editable; never count skipped reps as performed. If a set is skipped, mark it skipped and apply its configured rest if another work step follows; skipped rest advances to the next work.
- During rest following a confirmed repetition set, display its actual repetitions and optional weight. The same result is visible when recovering that rest. During that rest (including a manual pause), Edit confirmed set changes only its reps and optional weight. Saving preserves the timer, updates subsequent weight suggestions and never adds a second step. Once the next work starts, the correction expires.
- While paused, open the queue and select **Replace in this round** on the first set of an unstarted entry. Preview the old and new targets before confirming. The change applies to every set of that entry in the selected round, survives process death and records the performed exercise in history. Other rounds and the saved program keep their original targets.
- Open the workout queue to see ordered sets and rounds without pausing. During work, **Skip set without rest** advances directly to the next set. **Skip exercise** requires confirmation and skips the remaining sets of that program entry in this round, with zero work time on unstarted sets. Later entries using the same exercise and later rounds are unchanged.
- Controls: pause, resume, skip, stop with confirmation, confirm reps; show current phase, exercise, remaining time or target, set/round, progress, and next exercise.
- On develop, a repetition set suggests the last confirmed weight for that exercise in this session, then the most recent weighted repetition record, or leaves the field empty. Clearing the field is a valid choice. A separate line identifies the matching set from the previous run of the program or labels the latest compatible record. Repetitions start at the planned target.
- Confirming a repetition set requires a positive whole number. For no repetitions, use Skip. Actual weight may be omitted or explicitly zero.
- Ending a session does not imply every set was performed. Count only completed timed sets and confirmed positive rep sets toward fulfillment. Show the integer percentage rounded down when the original set count is known. Legacy normal endings use all recorded steps (including skips); stopped/interrupted history without a saved plan count shows performed sets only. Never infer a historical target from the current program.
- During preparation, rest and timed work, signal the last three seconds with short tones. Use one long tone at a work boundary, including manual completion. Coincident boundaries share one tone. Pause/resume must not replay signals. Sound and vibration remain customizable; do not emit stale cues after delayed processing.
- Spoken workout guidance is on by default and has its own Settings switch. Announce preparation, each exercise by name, rest and the final outcome in the app language using installed offline speech. With no preparation, announce the first exercise directly. Leave a 300 ms gap after a long tone before narrating. In a timed phase, play a phrase only if it can finish before the three-second countdown (or before the phase ends if sound cues are off). Otherwise skip the phrase and keep the countdown on time. If no compatible voice is installed, keep the visual and configured nonverbal cues.
- Timer is accurate across UI recreation, rotation, screen lock and background execution within supported Android conditions. Provide persistent notification controls while active if permitted. For explicitly paused sessions no work time accrues.
- On develop, spoken guidance also announces halfway through each timed work set, based on active time. Skip stale prompts and prompts that would overlap exercise narration or the final countdown. No halfway prompt during preparation, rest or manual repetitions.
- Keep the display on while the visible player counts down preparation, timed work or rest. Pausing, waiting for manual repetitions, finishing or leaving the player restores the system screen timeout.
- Save checkpoints and final outcomes exactly once. Following process loss/reboot/long interruption, offer safe resume or finish as interrupted, never assume the user performed missed work while the app could not observe it. Device force-stop is not guaranteed to continue timing or notification delivery.
- Completed, cancelled and interrupted statuses distinguish outcomes. On Pulse development builds, only sessions with at least one completed set enter history. A zero-completion result still shows skipped and unreached sets and offers Home only; recorded results also offer Statistics. Existing records are preserved.

## M2 — History and customization

- Personal exercises: create, edit, archive, import local stills and preserve references/history. No camera, contacts or broad file access needed.
  - Archiving hides an exercise from the library and new selections. Saved entries remain editable and playable. A mode used by a saved entry cannot be disabled until that entry is changed or removed. Names in recorded sessions stay as they were at workout start.
- History: date/program/status filtering, full per-step record, actual work/rest time, completed/skipped sets/reps and optional entered weight. Editing a program must not rewrite past sessions.
- Calendar: month navigation and dates with sessions; tapping day lists sessions. Record session instant, originating local date/timezone and duration; show the original local date consistently.
- Progress: completed workout count, active/work or total elapsed duration clearly labeled, confirmed repetitions/sets, and entered weights by exercise. Never mix incomparable units or imply estimated/target values are actual.
- Local backup/restore using a user-selected file location; no cloud dependency, preview and confirm replacement; do not silently overwrite history.
- Upgrades switch to the two submitted programs and retire the previous prototype exercises and programs that use them. Personal exercise records, photos and historical sessions remain local. Import rejects archives with program entries that reference retired movements; it does not substitute a different exercise.
- Settings: English/Ukrainian, follow-system/light/dark, sound and vibration, accessible preferences.

## M3 — Deferred ideas

Accent customization, advanced workout structures and richer reports. Design for these extensions now without building them prematurely.

**Idea under discussion, not scheduled: offline program sharing.** A user could paste a shared program code or AI-generated JSON, preview it and save a new editable program. This would import one program rather than restore a backup. The proposal matches built-in exercises by stable ID across languages, carries text descriptions for custom exercises, and lets the recipient resolve missing exercises without overwriting local ones. The interchange format and media support have not been decided.

## Nonfunctional acceptance

- Fully functional offline; internet permitted only for the optional updater. No workout data may be sent. Startup checks are non-blocking, interval-limited and disableable. Manual checks, release notes, progress, cancellations and retries belong in Settings. Updates are always optional and must preserve local data.
- Smooth responsive UI, no database/disk work on main thread, no busy-loop timer; handle lifecycle changes and error/empty states.
- User data survives normal app updates; migration tested once schema changes. No destructive fallback or implicit cloud backup; configure Android backup/data extraction rules to honor offline/private intent.
- Localization from initial UI, accessible contrast and labels, scaled text without clipping.
- Reproducible wrapper-based build in WSL; emulator and real device verified before prototype acceptance.
- Scope intentionally excludes wearable integration, social features, subscriptions, health platform integration, automatic rep sensing, remote sync and Google Play publication.
