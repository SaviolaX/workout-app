# Agent instructions — Personal Workout

These instructions apply to the entire repository. Follow user instructions and more specific applicable repository instructions. This is a personal, native Android, offline-only application.

## Required reading at the start of every session

1. [PLAN.md](PLAN.md) — authoritative implementation order and progress.
2. [README.md](README.md) — project overview.
3. [Requirements](docs/REQUIREMENTS.md) and [Architecture](docs/ARCHITECTURE.md).
4. [Development](docs/DEVELOPMENT.md), [Testing](docs/TESTING.md), [Design](docs/DESIGN.md) and [Decisions](docs/DECISIONS.md) as relevant; read all for the initial setup.
5. Inspect the current repository, branch, working tree, recent commits and existing code before changing anything. Do not assume a clean or empty repository.

## Mandatory work cycle

- Select the first unchecked, unblocked task in PLAN.md whose prerequisites are complete. Work on one task at a time. If the user explicitly selects a different task, respect it and record the dependency implications.
- Confirm the scope and acceptance criteria. Ask before making consequential product decisions, changing agreed scope, installing privileged tools, changing global configuration or performing destructive operations. Make reasonable reversible implementation decisions yourself.
- Implement the smallest coherent change that satisfies that task; add or update relevant tests and documentation.
- Run relevant checks; record exact commands and results. Distinguish passed, failed, and not run. Never fabricate results or conceal failures.
- Review the diff, check for accidental changes, secrets, absolute machine paths, generated binaries and unrelated user edits.
- Only when every acceptance criterion is met, check the task in PLAN.md and add a concise completion note underneath it with verification evidence and any remaining limitations. Partial work stays unchecked; use a BLOCKED note if necessary.
- Commit the implementation, tests, documentation and task checkbox in **one local Git commit for that task**. Use Conventional Commits (e.g. `feat(training): implement timed phases (M1.5)`). Do not defer commits, combine unrelated tasks, or make empty commits to claim progress. If a setup task changes only the workstation, commit its reproducibility documentation and verification evidence.
- Verify the commit succeeded, then continue to the next task. Report the task ID, commit hash and checks. Do not put a commit's own hash into files being committed; the commit message and Git history provide that mapping.
- If a required check or commit cannot be completed, stop at a coherent state, leave the task unchecked (restore the checkbox if commit failed), explain the blocker, and request what is needed. Do not silently skip required tasks. Do not mark a device test passed without a device.

## Git and workspace safety

- Work in the existing Git repository. If none exists, ask before choosing a repo location or initializing it. Preserve the user's branch, changes and commits.
- Never use reset --hard, clean -fd, forced checkout, rebase shared history, force-push, delete branches, or overwrite user changes without explicit permission.
- Stage only files/hunks for the current task. Inspect staged changes. If unrelated edits conflict with task changes, ask; never stash or discard them automatically.
- Never push, publish, open a pull request, change Git remotes or alter global Git identity without an explicit request. If Git identity is missing, ask for a repository-local identity. Do not invent one.
- Keep build outputs, SDKs, local.properties, IDE-local state, credentials, keystores, logs containing user information and personal exercise data out of version control. Commit the Gradle wrapper and reproducible project configuration.

## Engineering rules

- Kotlin + Jetpack Compose + Material 3. Native Android only. No accounts, backend, ads, telemetry, analytics, remote assets, or runtime network access.
- Maintain clear feature/layer boundaries; domain rules and workout state machine must not depend on Android UI or storage. No feature-to-feature cycles, service locator globals, or giant activity/ViewModel. Prefer composition, immutable models, explicit dependencies and focused interfaces where they enable testing or isolation.
- Start with a small number of meaningful modules, then split when justified. Do not add frameworks or abstractions just because they are popular. Verify official compatibility before selecting versions; pin stable dependencies in the Gradle version catalog.
- Follow Kotlin conventions, structured concurrency, lifecycle-aware state observation, unidirectional data flow. Handle error, empty, and loading states. Do not swallow exceptions or block the main thread.
- All UI strings, accessibility labels, plurals, and time/date formatting must be localization-ready; English default and Ukrainian resources from the first UI task. Never translate identifiers or user-entered text. Use theme tokens, not hard-coded UI colors; support system/light/dark appearance from the first UI task.
- Use stable local IDs and explicit Room migrations; never use destructive migration fallback for user data. Separate persisted records from domain and UI models as appropriate.
- Keep exercise media replaceable through a small abstraction; prototype uses original or properly licensed local static assets. Do not copy external GIFs or third-party exercise art without verified permission/license. Record provenance and review exercise depictions.
- Model the workout as a deterministic state machine with injected monotonic clock and effects. Never make a UI countdown the source of truth. Verify background behavior against actual target Android rules.
- Test meaningful behaviors as specified in docs/TESTING.md. A bug fix should add a regression test when practical. Do not relax tests solely to make a build pass.

## Documentation

- README.md stays short: what the app does, status, major stack, link to detailed development and requirements. No full architecture, setup commands, task logs or changelog.
- Update PLAN.md for progress; REQUIREMENTS.md for agreed behavior; ARCHITECTURE.md for boundaries/data design; DEVELOPMENT.md for reproducible setup/build/run; TESTING.md for checks; DESIGN.md for UX/theme/localization; DECISIONS.md for significant tradeoffs and changes.
- All repository documentation is English. Keep documentation synchronized with the implementation in the same task commit. Mark planned vs implemented behavior explicitly. Avoid duplicate sources of truth.
- Do not invent third-party APIs, SDK versions, or test results. Use official documentation, and record the compatibility/version choices and rationale when setup is performed.

## Session handoff

At the end of a session, summarize completed task IDs and local commits, tests actually run, known blockers, and the exact next unchecked task. Leave PLAN.md and the working tree in an honest, resumable state. Do not claim the app has been built, installed or tested if it has not.
