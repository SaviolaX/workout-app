# Technical decisions

Record major changes as new dated entries: context, alternatives, decision, consequences and status. Preserve history; mark superseded entries and link replacements. Do not mark a proposed decision accepted if owner approval is required. This is not a task log; see PLAN.md.

## Agreed baseline

- **D001 — Native Android / Kotlin + Jetpack Compose. Accepted.** Android-only personal app; direct platform APIs and mature Jetpack components make lifecycle, notifications, local storage and testing straightforward relative to adding a cross-platform bridge. Flutter and React Native were considered; cross-platform support is not a current goal. Native choice does not guarantee background execution.
- **D002 — Offline-only. Network restriction superseded by D012.** Original policy excluded all runtime networking. Room/SQLite for records and DataStore for small preferences. Explicit local backup in M2. User data not sent off-device.
- **D003 — Development environment. Accepted.** WSL for source/toolchain/build; Windows Android Emulator and physical phone for runtime verification. Exact interop/test route is to be verified; default fallback Windows adb installation of Linux-built APK.
- **D004 — Prototype artwork. Accepted.** Still images first; design replaceable media references. Expand to original/licensed animations after functional prototype. Do not assume rights to third-party GIF discussed earlier.
- **D005 — Training modes. Accepted.** Timed auto-advance and manual rep confirmation, no automatic rep detection.
- **D006 — Languages and appearance. Accepted.** English and Ukrainian, localization and theme architecture from start; light/dark/system. Documentation and commit messages English.
- **D007 — App identity. Accepted.** Personal Workout is the working display name. Owner confirmed permanent Android application ID `dev.saviola.personalworkout`. Release signing is deferred.

## Proposed engineering defaults

- **D008 — Small module structure. Proposed.** app/domain/data boundaries, feature packages then extract modules when justified. Alternatives: one module with layers or many feature modules. Prioritize testability without overengineering. Agent may implement this reversible baseline and document changes.
- **D009 — Deterministic engine + durable history. Proposed.** Monotonic time, serialized transitions/effects, immutable session snapshots and checkpoints. Validate actual Android background behavior; safe pause/recovery on ambiguous process loss. Requires clock/transition tests.
- **D010 — Stable toolchain. Selected in M0.1.** JDK 17, Gradle 8.13, AGP 8.13.2, Kotlin and Compose compiler plugin 2.3.21, compile/target SDK 36, Build Tools 35.0.0. The [AGP release matrix](https://developer.android.com/build/releases/agp-8-13-0-release-notes) lists this JDK, Gradle and Build Tools combination, supports API 36 and adds Kotlin 2.3 support in 8.13.2. The [Kotlin compatibility table](https://kotlinlang.org/docs/gradle-configure-project.html) covers both selected build tools for 2.3.21; the [Compose compiler plugin](https://developer.android.com/develop/ui/compose/compiler) follows the Kotlin version. Pin project dependencies and verify the build in M0.2; confirm minimum API against the owner's phone.
- **D011 — Product defaults. Proposed.** Basic sets/rounds, initial preparation once, rest between work steps, no final rest, optional weight/notes, safe validation limits to be specified. Theme proposed neutral/teal. Revisit with owner if behavior changes materially.

## Reference material for implementation

**D012 — Optional updates (supersedes D002's network prohibition). Accepted.** All workouts, storage and media remain local and usable offline. Permit runtime HTTPS exclusively for optional stable application updates. Use public GitHub Releases initially; keep the source replaceable. Never ship credentials or send workout data. Release infrastructure precedes program editing; public distribution remains owner-authorized.

**2026-12-19 — Prototype media scope (D004 update).** Owner chose one neutral local image for all exercises while testing logic. Exercise-specific drawings and technique review are deferred.

- Android architecture and offline data: https://developer.android.com/topic/architecture
- Architecture recommendations: https://developer.android.com/topic/architecture/recommendations
- Test fundamentals: https://developer.android.com/training/testing/fundamentals
- Foreground service requirements: https://developer.android.com/develop/background-work/services/fgs
- Compose: https://developer.android.com/develop/ui/compose
- Localization: https://developer.android.com/guide/topics/resources/localization

## Local animation decoder evaluation

The existing dependencies do not supply animated WebP on API 26–27. Android's `ImageDecoder`/`AnimatedImageDrawable` starts at API 28. [APNG4Android](https://github.com/penfeizhou/APNG4Android) 3.0.5 from Maven Central provides separate `gif` and `awebp` modules and a shared `frameanimation` module. Their published POMs declare Apache-2.0. The GIF AAR includes JNI libraries for armeabi-v7a, arm64-v8a, x86 and x86_64; the WebP and common AARs contain no native libraries. No runtime networking is needed to decode a private file.

An isolated debug build with both modules on the implementation classpath measured 25,102,962 bytes versus 20,575,514 without them (+4,527,448 bytes; unshrunk universal APK). The initial probe used the instrumentation classpath only. `LegacyDecoderTest` checks the actual pixels in the first and second frames of both fixture formats on API 27 and 30. The app now uses those modules only for playback on API 26–27; on newer devices it uses the platform drawable. The integrated debug APK measured 21,580,785 bytes and contained the four GIF ABIs and `assets/licenses/APNG4Android.txt`. Device tests captured both formats changing color in the full-view renderer on API 27 and 30. Cold restore and repeated navigation acceptance remain in PLAN.md.
