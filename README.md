# Personal Workout

A personal, offline-first Android workout assistant for creating custom workout programs, running timed or repetition-based sessions, and keeping a local training history. Optional app updates are the only network feature.

Built with Kotlin and Jetpack Compose. No advertisements, accounts, backend, analytics or required internet connection during use.

**Status:** [Version 0.4.0](https://github.com/SaviolaX/workout-app/releases/tag/v0.4.0) includes optional in-app updates and an offline bilingual library of 15 searchable exercises. The development build also supports creating programs and running timed or repetition-based workouts with screen-off timing, sound, vibration and notification controls. Interrupted workouts can resume from a saved checkpoint. A local log shows each session’s date and outcome.

The development build also lets you create personal exercises with local JPEG or PNG images. Archived exercises remain usable in existing programs. History can be filtered by date, program and outcome; each session shows recorded set results.

## Project documents

- [Development plan](PLAN.md)
- [Agent instructions](AGENTS.md)
- [Requirements](docs/REQUIREMENTS.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Development setup](docs/DEVELOPMENT.md)
- [Testing](docs/TESTING.md)
- [Design](docs/DESIGN.md)
- [Technical decisions](docs/DECISIONS.md)
- [Releases and updates](docs/RELEASES.md)

Development targets Android using WSL for builds and a Windows-hosted emulator or physical Android device for runtime verification.
