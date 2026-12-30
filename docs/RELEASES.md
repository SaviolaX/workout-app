# Releases and application updates

Latest stable release: [0.7.0 (code 9)](https://github.com/SaviolaX/workout-app/releases/tag/v0.7.0). In a signed release build from 0.3.1 onward, check for updates in Settings, download the update and confirm installation. For a manual upgrade, install [workout-0.7.0.apk](https://github.com/SaviolaX/workout-app/releases/download/v0.7.0/workout-0.7.0.apk) over the existing release. The in-app updater uses the identical `workout.apk`; `workout.apk.sha256` covers both filenames.

## 0.7.0 release record

[PR #8](https://github.com/SaviolaX/workout-app/pull/8) merged at `bf4274f`. The [publication workflow](https://github.com/SaviolaX/workout-app/actions/runs/52735167209) succeeded. Both downloaded APKs passed `sha256sum -c` and `cmp`; `release.json` matched the byte count (16,994,198) and SHA-256 (`a63ce441b5d7e6e12fc3f287ca0de886b3150e3e8ecec2359362ec6ec643df27`). `aapt2` and `apksigner` confirmed the stable package, version and existing signer.

Version 0.7.0 (code 9) includes the Pulse redesign, workout countdown screen-awake behavior and adaptive launcher icon. `bash scripts/test-check-release.sh`, offline debug and instrumentation builds, domain and debug unit tests, debug/release lint and signed release assembly passed. `aapt2` confirmed the stable package and version; `apksigner` confirmed the existing release signer. The APK includes both bundled fonts' OFL notices.

On a fresh API 30 emulator, installed the checksum-verified public 0.6.0, switched to Ukrainian and updated with `adb install -r`. The signed candidate retained the first-install timestamp, opened Home in Ukrainian and showed both programs. No candidate installation on the owner's phone; the Pulse phone acceptance record is in [Testing](TESTING.md#pulse-acceptance-2026-12-29-pk8).

## 0.5.0 release record

[PR #6](https://github.com/SaviolaX/workout-app/pull/6) shipped offline program editing, background workout controls and recovery, personal exercises with local images, and session history with filters and a calendar. The bilingual catalog contains 20 built-in exercises. For older sessions, history leaves unmeasured rest times unknown.

The [publication workflow](https://github.com/SaviolaX/workout-app/actions/runs/51025452651) succeeded for tag `v0.5.0` at `271d339`. Both published APKs passed `sha256sum -c` and `cmp`. `release.json` matched the downloaded bytes (10,024,876; SHA-256 `fc80a693af63ad4491f6da04326769e56a15092f5a4db7d24cca58a1876647a8`). `aapt2` confirmed `dev.saviola.personalworkout`, version 0.5.0/code 7; `apksigner` verified the release signer documented below.

Candidate verification: release guard fixtures, debug assembly, JVM tests, debug/release lint and a signed release build passed. `aapt2 dump badging` and `apksigner verify --print-certs` confirmed the stable package, code 7 and existing release signer. On an isolated API 30 emulator, installed the checksum-verified published 0.4.0, selected dark appearance and installed the signed candidate with `adb install -r`. First-install time and the dark selection were retained; cold launch, custom exercise library and History calendar entry passed. This was a manual candidate upgrade, not a live stable-channel download. No candidate installation on the owner’s phone.

**0.3.1 (code 5)** is the first published version with the install action. The 0.3.0 workflow built and signed the APK but stopped before creating a release. Its tag remains unchanged. See [M0.16](../PLAN.md) for the device verification record.

## 0.6.0 release record

Version 0.6.0 (code 8) includes the two illustrated offline programs, workout narration and countdowns, the current-rest extension, progress statistics and local backup/restore. On upgrade the pre-submission catalog and programs using its exercises are retired. History and personal exercise records remain local.

The [publication workflow](https://github.com/SaviolaX/workout-app/actions/runs/52312353992) succeeded at `389d41e`. Both downloaded APKs passed `sha256sum -c` and `cmp`; `release.json` matched their 16,772,407 bytes and SHA-256 `56355c9510b934960ae321b66d78b01ce00dac316fbea90003adea2a4db25310`. `aapt2` confirmed the stable package and version; `apksigner` verified the documented release signer.

## Post-0.5.0 release rehearsal

On 2026-12-28, the API 30 emulator started with the checksum-verified published 0.5.0 APK: no saved programs and the old exercise library. `adb -e install -r` installed a local signed rehearsal build with temporary Gradle version overrides (0.6.0/code 8). The original install timestamp was unchanged. On launch the Programs screen showed the two submitted workouts and the library showed 17 exercises. One cold launch took 372 ms; the exercise screen sampled 47,949 KiB total PSS. These are observations, not performance thresholds. The temporary emulator install was removed. No stable-channel download of an unpublished update was attempted.

`aapt2 dump permissions` on the signed APK showed the seven declared platform permissions (Internet, foreground service and its special-use type, notifications, vibration, wake lock and package installation) and AndroidX's app-private signature receiver permission. `apksigner verify --print-certs` matched the documented signer. Standard Android backups are disabled; Android 12+ extraction rules also exclude app data from cloud backup and device transfer. User-selected local archives remain available. UI.1 covers two font scales, contrast and touch targets on API 30; TalkBack remains deferred. Release lint reported zero errors and 13 warnings.

**License inventory:** The resolved `:app:releaseRuntimeClasspath` contained 138 external Maven components including platform/variant metadata. AndroidX, Kotlin, coroutines, JetBrains annotations, Okio, JSpecify and Guava ListenableFuture declare Apache-2.0 (Guava inherits its parent POM's license). The DataStore repackaging of protobuf declares BSD-3-Clause. The APK contains Apache license text under `META-INF/androidx/` and the [protobuf notice](../app/src/main/assets/licenses/protobuf.txt) in `assets/licenses/`. The two program submissions supply the 16 reviewed JPEGs under the [owner's recorded permission](../programs/README.md). No prototype browser assets are bundled. Recheck the resolved licenses and packaged notices whenever dependencies or media change.

## Branches and authorization

Source and distribution repository: public `SaviolaX/workout-app`. If it becomes private, stop and agree on public release-only distribution or manual authenticated download; never ship a GitHub token.

Follow the [agent workflow](../AGENTS.md). Work on develop; main receives only owner-authorized release PRs. In this single-maintainer repository the owner can review their own PR diff and merge after required CI succeeds. GitHub requires the PR and check, but zero approving reviews from other accounts. Direct pushes, force pushes and deletion remain blocked, with no bypass actors. The owner must approve the specific scope, commit and version; development approval does not count.

## Versioning and signing

Keep `dev.saviola.personalworkout` for in-place updates. Use stable `MAJOR.MINOR.PATCH`, a `v`-prefixed matching release tag and an integer code strictly greater than all prior published codes. Bump patch for fixes, minor for compatible features and major for breaking changes. Development builds are not stable-channel releases. Verify the packaged manifest against the proposed metadata before tagging.

Edit `workoutVersionName` and `workoutVersionCode` in root `gradle.properties` together. Check prior release metadata before choosing the next code; local syntax/range checks do not query GitHub. Debug appends `-dev` to the same base version and uses the same code. A separate debug ID would allow parallel installs but would isolate existing development data. Keep the established ID on both variants. A debug install is not a migration path to a differently signed release.

The owner retains a persistent release keystore, alias and passwords outside Git. Before generating a key, locate existing credentials and compare the SHA-256 certificate fingerprints from `apksigner verify --print-certs` on the candidate and installed APK. Debug keys are not release credentials. Android rejects a different signer for the same package. Uninstalling normally deletes local data; never uninstall to resolve this without informed approval.

Keep two encrypted backups in independent locations and passwords in an owner-controlled password manager. Test recovery in a private temporary directory: restore, sign a disposable APK, compare its certificate to the recorded public fingerprint, then remove temporary credentials. Losing the release key can prevent in-place updates. Do not silently issue a replacement. Provision Actions environment secrets only with owner approval; reconstruct credentials only on the trusted release runner, never log them or include them in artifacts.

## Workflows and publication

### Building and verifying a release APK locally

Set `WORKOUT_SIGNING_DIR` only for the trusted build. It points to a private directory outside the checkout containing `release.p12` (PKCS12, alias `workout-release`) and `keystore.password` (same store and key password). Without this variable Gradle builds an **unsigned** release APK for inspection; that file must not be distributed. A partial configured credential set is an error. Debug always uses Android debug signing.

```bash
WORKOUT_SIGNING_DIR="$HOME/.local/share/personal-workout-signing" \
  ./gradlew --no-daemon --no-configuration-cache :app:assembleRelease
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

Expected public release signer SHA-256 (hex):
`c9b0f1859f389ea27acefaf371ed0003e996f1e20b2a3a021aaaf97cf36e98b0`.
For device compatibility, pull the installed base APK reported by `adb -d shell pm path dev.saviola.personalworkout` and run the same `apksigner verify --print-certs` on that copy. Compare fingerprints before attempting installation. No device changes are needed for this check.

### GitHub Actions

[`ci.yml`](../.github/workflows/ci.yml) runs on PRs targeting main (including updates to an open PR), or manually through **Android CI → Run workflow** once the workflow is on the default branch. Ordinary development pushes do not trigger it. **Android build and checks** is required for merging. The job validates the wrapper, uses JDK 17 and SDK 36, caches Gradle dependencies and runs debug builds, tests and lint with read-only repository access. Successful manual runs retain a debug APK artifact for seven days; it is for testing, not stable distribution. Release signing secrets must never reach PR builds.

After approval, fetch both branches, run automated and required device checks, review signing and versions and prepare notes. Open develop → main PR; merge after review and required checks. Tag that released commit only as authorized. Gate publication on authorized tag/manual action, main ancestry, stable SemVer and matching packaged version/code; run checks, sign APK, verify signer, calculate SHA-256 and byte length, and generate release metadata. Grant contents write only to publication. Publish stable APK, checksum, metadata and reviewed notes together. Download published assets, verify digest, package, signer and version, then synchronize develop safely. Abort on discrepancy; never replace an existing release silently.

Before first dispatch, configure a GitHub **release** environment restricted to main with the owner as its deployment reviewer, self-review permitted and no admin bypass. This lets the owner confirm their own deployment after dispatch. Do not dispatch or provision credentials before verifying these controls. With separate owner authorization, set environment secrets `WORKOUT_KEYSTORE_BASE64` (base64-encoded PKCS12) and `WORKOUT_KEYSTORE_PASSWORD` (password). Do not set repository-wide signing secrets. No release credentials are needed to review a PR.

After the authorized stable tag exists, select **Publish approved Android release → Run workflow → main**, enter the exact tag and reviewed notes, then approve the environment deployment after checking the commit. A tag push alone never publishes. The workflow requires the tag to match the dispatched main commit; if main has advanced, stop and confirm scope. It rejects a non-increasing code or unreadable previous stable metadata. It verifies the signed APK, downloads and compares the draft assets before making them public, then repeats verification. If a run stops after creating the draft, inspect its assets before taking further action; never delete or overwrite a release automatically. The user downloads `workout.apk` from the published release, not the CI debug artifact.

## Update and test procedure

Use only trusted HTTPS endpoints and validated redirect targets. Skip prereleases/drafts, validate lengths, hashes, package name, trusted certificates and strictly increasing code. Keep bounded downloads in private storage; discard invalid/obsolete files. Offline, throttled and interrupted checks leave workouts usable; honor server retry times. Startup checks respect preferences and never interrupt workouts. Installation is user-initiated through Android confirmation; request unknown-source permission only when necessary. No forced updates.

On the Windows-hosted emulator and Xiaomi Mi 9T, inspect existing installation first. With an approved same-key baseline, create sample programs/settings and record database, history and media fixtures as applicable. Discover a newer signed APK via controlled distribution, download, verify, confirm installation, check installed version and compare all records. Repeat offline and test failure paths. Test explicit Room migrations whenever schema changes. Record actual results per device. For failed updates inspect source availability, rate limits, free space, package/code/signer and permission state; retry safely without clearing data.

References: [Android app signing](https://developer.android.com/studio/publish/app-signing), [versioning](https://developer.android.com/studio/publish/versioning), [GitHub protected branches](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches), [release assets API](https://docs.github.com/en/rest/releases/assets).
