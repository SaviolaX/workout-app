# Agent instructions — Personal Workout

These instructions apply to the entire repository. Follow user instructions and more specific applicable repository instructions. This is a personal, native Android, offline-first application.

## Session initialization

Read this file and apply the startup quota check below. If paused, inspect only what is needed for a safe handoff. Otherwise read any local handoff before switching branches, inspect the branch, working tree and recent history, then run `git fetch origin`. If fetch fails, report the failure; do not assume synchronization. Inspect `origin/main` and `origin/develop` where available and compare local/upstream commits (`git branch -vv`, `git rev-list --left-right --count HEAD...@{upstream}` on a tracking branch). Safely switch to the appropriate development branch; fast-forward from its own upstream when behind. Inspect ahead commits before publishing. Fetching main never authorizes merging it into develop. Stop for unexpected divergence, conflicts, significant architectural inconsistencies, or changes that would be displaced. After synchronization, read:

1. [PLAN.md](PLAN.md) — authoritative implementation order and progress.
2. [README.md](README.md) — project overview.
3. [Requirements](docs/REQUIREMENTS.md) and [Architecture](docs/ARCHITECTURE.md).
4. [Development](docs/DEVELOPMENT.md), [Testing](docs/TESTING.md), [Design](docs/DESIGN.md) and [Decisions](docs/DECISIONS.md) as relevant; read all for the initial setup.
   Read [Releases](docs/RELEASES.md) for versioning, signing, CI and updater work.
5. Inspect the current repository, branch, working tree, recent commits and existing code before changing anything. Do not assume a clean or empty repository.

## Context and token efficiency

- Complete session initialization once per session. Reuse current findings across tasks. Refresh affected context after changes, branch switches or context loss, and whenever uncertain.
- Start with targeted searches and relevant code, callers and tests. Exclude build outputs and caches from routine searches. Expand the review when dependencies, risk or failures warrant it.
- Run checks to completion and preserve exit codes. Show concise Gradle and CI summaries with actionable diagnostics. Inspect full logs when needed. Avoid repeated log dumps and unchanged polling output.
- Keep updates brief. Report new findings, decisions and blockers without repeating the plan or pasting diffs. Retain required task IDs, commands, results and commit evidence.
- Never trade required reading, verification, diff review, Git safeguards or release checks for token savings.

## Usage limits and task admission

- For development sessions, check quota at startup before expensive work, before each new task, after each verified push and at meaningful milestones during long tasks. Reuse a fresh result for adjacent checks. Refresh after a long interruption or account change. Do not poll while idle. Read-only questions need no quota check.
- Run this in WSL using the same ChatGPT account and workspace as development. Bash aliases may be unavailable in agent shells.

```bash
monitor="${scripts:-$HOME/Scripts/}"
python3 "${monitor%/}/codex-limits.py" --agent
```

- Use Python 3.9+ (use `python` if it is the available compatible interpreter). The monitor reads the default Codex group. For a confirmed separate model group, also check it with `--bucket ID` and follow the stricter result. Never assume unrelated quotas are interchangeable. If account or group applicability is uncertain, treat the result as UNKNOWN.
- Read 5H and WEEK as remaining percentages. Use MODE and MAX_TASK together. A successful exit alone does not authorize work. The monitor retries unavailable data once internally. Missing tool, failed execution, malformed output or UNKNOWN means no new autonomous task. Explain the blocker and hand off. Never expose credentials or install tools just to bypass this gate.

| Mode | 5H remaining | WEEK remaining | Largest new task |
| --- | --- | --- | --- |
| NORMAL | >=50% | >=20% | EXTRA_LARGE |
| MODERATE | >=30% and <50% | >=10% and <20% | MEDIUM |
| CONSERVATIVE | >=15% and <30% | >=5% and <10% | SMALL |
| FINALIZATION | >=10% and <15% | — | NONE |
| STOP | <10% | <5% | NONE |

Evaluate each column independently and use the stricter mode. These are local planning thresholds. They cannot guarantee completion. A reported hard limit overrides percentages.

- Estimate the full cost including investigation, implementation, tests, documentation, commit, push and handoff. SMALL covers isolated fixes, MEDIUM a bounded feature, LARGE cross-layer changes or migrations, EXTRA_LARGE major redesigns. Use the higher size when uncertain. Reserve enough capacity to verify and hand off even when the size fits.
- This gate overrides automatic continuation. If the next item is too large, pause without skipping it. Split only into independently verifiable tasks consistent with the agreed plan. Never mark a parent complete after only a subtask.
- FINALIZATION allows finishing existing work if feasible. STOP or UNKNOWN means secure current work promptly and hand off. Complete required Git steps for fully verified work when safe. Never rush a release, weaken checks, commit partial work as complete or discard edits. If interrupted, record any pending verification, commit or push explicitly. End the turn without waiting for a reset.

## Mandatory work cycle

- Select the first unchecked, unblocked task in PLAN.md whose prerequisites are complete. Check task admission before starting. Work on one task at a time. If the user explicitly selects a different task, respect it and record the dependency implications.
- Confirm the scope and acceptance criteria. Ask before making consequential product decisions, changing agreed scope, installing privileged tools, changing global configuration or performing destructive operations. Make reasonable reversible implementation decisions yourself.
- Implement the smallest coherent change that satisfies that task; add or update relevant tests and documentation.
- Run relevant checks; record exact commands and results. Distinguish passed, failed, and not run. Never fabricate results or conceal failures.
- Review the diff, check for accidental changes, secrets, absolute machine paths, generated binaries and unrelated user edits.
- Only when every acceptance criterion is met, check the task in PLAN.md and add a concise completion note underneath it with verification evidence and any remaining limitations. Partial work stays unchecked; use a BLOCKED note if necessary.
- Commit the implementation, tests, documentation and task checkbox in **one local Git commit for that task**. Use Conventional Commits (e.g. `feat(training): implement timed phases (M1.5)`). Do not defer commits, combine unrelated tasks, or make empty commits to claim progress. If a setup task changes only the workstation, commit its reproducibility documentation and verification evidence.
- Verify the commit, push it to its remote development branch, verify the remote tip, then recheck quota and continue only if the next eligible task passes admission. If push fails, retain the commit, report the failure and resolve synchronization before proceeding. Report task ID, commit hash and checks. Do not put a commit's own hash into files being committed.
- If a required check or commit cannot be completed, stop at a coherent state, leave the task unchecked (restore the checkbox if commit failed), explain the blocker, and request what is needed. Do not silently skip required tasks. Do not mark a device test passed without a device.

## Git and workspace safety

- Work in the existing Git repository. If none exists, ask before choosing a repo location or initializing it. Preserve the user's branch, changes and commits.
- `develop` is the primary development branch. Use `feature/*` or `fix/*` when isolation is justified. If develop is absent, create and publish it from the verified development state, preserving unpublished work (including work on main). Never reset or rewrite main to bootstrap develop.
- `main` is the protected stable release branch. Never develop, commit or push directly to main. Never force-push, rewrite remote history or discard uncommitted user changes. Avoid destructive cleanup, forced checkout and branch deletion.
- Stage only files/hunks for the current task. Inspect staged changes. If unrelated edits conflict with task changes, ask; never stash or discard them automatically.
- Verified development pushes are part of the mandatory work cycle. Changes to remotes, repository visibility, permissions, security settings or global identity require explicit approval. If Git identity is missing, ask for a repository-local identity.
- Keep build outputs, SDKs, local.properties, IDE-local state, credentials, keystores, logs containing user information and personal exercise data out of version control. Commit the Gradle wrapper and reproducible project configuration.

## Release authorization and protection

For every release, name the signed APK for manual download `workout-<version>.apk`, using the APK's version name without the tag's `v` prefix (for example, `workout-0.3.2.apk`). Publish the same bytes as `workout.apk` for existing in-app updaters and include both filenames in `workout.apk.sha256`.

Development approval is not release approval. Merging into main, creating a release tag and publishing a release require explicit owner authorization. Confirm scope; reconfirm if it changes materially. Fetch and inspect the latest remote state, verify acceptance criteria, run required automated and manual tests, check versions and signing, and prepare notes. Open a develop → main pull request. Merge only reviewed and approved changes after required checks pass. Tag the released commit with the authorized version, trigger publishing, verify the published APK and metadata, then safely synchronize develop with the released state.

Inspect protection settings and propose changes before applying them. Where supported, require reviewed pull requests and successful CI on main, block direct and force pushes and deletion, and prevent unauthorized bypass. Never bypass checks or protection. If protection is unavailable enforce these restrictions through this workflow.

For this single-maintainer repository the owner reviews the release PR diff and may merge their own PR after CI passes. No second GitHub reviewer is required. Explicit release authorization still applies.

## Engineering rules

- Kotlin + Jetpack Compose + Material 3. Core features must work offline. Runtime networking is permitted exclusively for optional application updates. No accounts, workout backend, remote workout assets, cloud synchronization, remote storage of personal data, ads, telemetry or analytics.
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

For development sessions, use a local `HANDOFF.md` in the repository root. Before creating it, verify it is untracked and safe to use. If needed, append `/HANDOFF.md` once to the local exclude file located by `git rev-parse --git-path info/exclude`. Verify with `git check-ignore -- HANDOFF.md`. Never stage it, change shared ignore rules or overwrite an unrelated file or symlink. If unavailable, provide the handoff in chat.

- At startup, read any prior handoff before switching branches. Verify branch, HEAD, local edits, upstream and PLAN.md before resuming. Resolve stale or conflicting state safely. Never reuse a previous quota reading for admission.
- At a pause or session end, refresh a single concise snapshot with timestamp, status (PAUSED_LOW_QUOTA, PAUSED_UNKNOWN, BLOCKED or COMPLETE), branch and HEAD, latest quota or unknown, completed IDs, checks and results, uncommitted files, pending Git steps, blockers and exact next action. Preserve unresolved notes across sessions. Omit secrets, raw logs and personal data.
- A quota pause alone is not a project blocker. Leave unfinished tasks unchecked. Do not create a commit just for a pause. Resume only on a new authorized session after rechecking quota.
