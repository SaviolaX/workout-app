# Personal Workout

A personal, offline-first Android workout assistant for creating custom workout programs, running timed or repetition-based sessions, and keeping a local training history. The planned optional updater is the only network feature.

Built with Kotlin and Jetpack Compose. No advertisements, accounts, backend, analytics or required internet connection during use.

**Status:** The debug app builds in WSL. The searchable bilingual library has 15 exercises with text instructions and a shared neutral icon. Local storage, navigation, and appearance preferences are implemented. Program editing and workout execution are planned.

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
