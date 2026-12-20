# Development and workstation setup

Status: WSL toolchain, Windows emulator, and USB installation and launch on an Android 11 phone verified.

## 1. Identify the environment

Start on a synchronized development branch per [agent policy](../AGENTS.md). For version bumps, signing and publishing see [Releases](RELEASES.md).

Use WSL Bash for source, build and local tests. Prefer a repository and SDK under the Linux home filesystem (e.g. ~/projects/personal-workout and ~/Android/Sdk), not /mnt/c, for case-sensitive paths and build performance. If user already chose a location, do not move it automatically.

Inspect before changing anything:

```bash
pwd
git status --short --branch
git --version
cat /etc/os-release
uname -m
df -h .
command -v java javac curl unzip adb sdkmanager || true
java -version
printf 'JAVA_HOME=%s\nANDROID_HOME=%s\n' "${JAVA_HOME:-}" "${ANDROID_HOME:-}"
```

Verify Windows interoperability, WSL version and network/download access. On Windows PowerShell: `wsl -l -v`. Prefer WSL2 if already available; do not convert distributions or change Windows networking without permission. If sudo, Windows installs or license acceptance are needed, ask the owner and explain the exact command. Never download/execute opaque install scripts or disable TLS validation to work around network failures.

## 2. Select and install toolchain

Before selecting versions, consult the official links below. Choose a mutually compatible stable Android Gradle Plugin (AGP), Gradle, Kotlin/Compose compiler setup, JDK and Android SDK. Use a supported compile/target SDK; choose minSdk based on actual phone compatibility (API 26 is a provisional reasonable floor, not a mandate). Record exact versions, sources and version constraints in DECISIONS.md and this file. No dependencies with '+' or snapshots.

Install only missing Git, JDK, curl/CA certificates, unzip and build tooling via the distribution's package manager (for Debian/Ubuntu, use apt after confirming OS and requested versions). Do not blindly install a random JDK or global Gradle; use the project Gradle wrapper once bootstrapped.

Download official Linux Android command-line SDK tooling into the Linux SDK directory; verify published checksum where available. Follow official installation instructions for the current tool (Android CLI or sdkmanager pathway). For a cmdline-tools SDK, preserve the expected cmdline-tools/<version>/bin layout. Set ANDROID_HOME and add appropriate SDK tool bin/platform-tools directories to PATH; ensure JAVA_HOME points to selected JDK. Avoid machine-specific paths in tracked files and do not replace user shell configuration wholesale. Use repository-local, ignored local.properties only if needed.

Install platform-tools, the selected SDK platform, build-tools if required, and SDK command-line tools. Review licenses with the owner and accept only as authorized. For a current compatible sdkmanager installation, examples (substitute actual versions):

```bash
sdkmanager --list
sdkmanager "platform-tools" "platforms;android-<compileSdk>"
sdkmanager --licenses
```

Record actual package commands and installed versions; do not run angle-bracket examples literally. Keep Linux SDK distinct from Windows SDK; avoid using Windows binaries as the Linux build toolchain.

Bootstrap Gradle wrapper via reputable official Gradle distribution or verified Android Studio scaffold (no arbitrary wrapper JAR). Check wrapper version and distribution checksum where available; commit scripts, wrapper JAR/properties, version catalog and build config. Mark gradlew executable. Confirm app ID and device SDK compatibility before setting a permanent ID.

## 3. Build and local checks

From the repository root with the environment exports below, the verified M0.2 build and checks are:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`. Use `./gradlew tasks --all` to discover other checks. The initial build downloads dependencies; a subsequent `--offline` build verifies cache completeness, not runtime offline behavior. Do not commit APKs or SDK caches.

## 4. Windows emulator and physical phone

Recommended simple split: build in WSL, run emulator on Windows with Android Studio/Device Manager and Windows SDK platform-tools. This avoids requiring Linux emulator acceleration or assuming WSL/Windows ADB servers discover each other automatically.

Owner installs/launches Windows Android Studio/emulator if absent, chooses compatible system image and enables virtualization if needed. Do not change Hyper-V, BIOS, firewall or expose ADB ports without permission.

For physical phone, owner enables developer options and USB debugging, connects to Windows, and accepts the debugging authorization prompt. Confirm device is authorized. Wireless debugging is optional with owner approval; do not expose ADB to public interfaces.

In Windows PowerShell, locate the actual Windows SDK directory and set an ADB path. Example (default SDK directory may differ):

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb version
& $adb devices -l
```

From WSL copy built APK to a user-approved Windows directory (e.g. /mnt/c/Users/<WindowsUser>/Downloads/personal-workout-debug.apk), or use a verified Windows-readable path. In PowerShell, install to the selected device with its serial from devices -l:

```powershell
& $adb -s "<serial>" install -r "$env:USERPROFILE\Downloads\personal-workout-debug.apk"
```

Check installed package/launch using actual application ID and activity (or launch manually). Never uninstall or clear data automatically to fix signature/version conflicts. Avoid recording serials or personal Windows paths in repo documentation.

For instrumented tests, the preferred workflow is a verified WSL Gradle-to-device ADB connection using supported networking or device forwarding. Do not start competing ADB servers unnecessarily. If unavailable, build app + test APKs in WSL (`./gradlew :app:assembleDebug :app:assembleDebugAndroidTest`), install both via Windows adb and run `adb shell am instrument -w <test-package>/<runner>` with actual configured runner; document exact commands and test results. Alternatively use Windows Android Studio to run tests with a compatible separate Windows toolchain when necessary. Do not claim connected tests pass solely from building the test APK.

## 5. Troubleshooting and reproducibility

- SDK/JDK mismatches: inspect wrapper/AGP compatibility and actual Gradle JVM; do not upgrade everything randomly.
- Network failures: distinguish DNS, TLS, proxy or download interruption; verify package integrity, retry safely and keep certificate checks enabled.
- Device not listed: check Windows USB drivers/authorization and emulator boot, correct ADB path/server, then interop. Do not weaken endpoint/firewall protections.
- Build should not depend on global Git config, machine paths, private keys, or secret SDK credentials.
- Keep a short machine-agnostic version table plus exact verified commands below once performed; record manual instructions separately from verified steps.

### Verified environment record

Ubuntu 24.04.5 LTS, WSL2 x86_64, kernel `6.18.58.1-microsoft-standard-WSL2`. `df -h .` reported 952 GiB available before setup. Git 2.43.0; owner authorized `git init`, existing identity available. From Windows System32, `cmd.exe /d /c ver` returned `10.0.26100.10251`. HTTPS access to Google's SDK repository XML returned 200.

After noninteractive sudo required a password, the owner ran `sudo apt-get install openjdk-17-jdk-headless unzip`. `dpkg-query -W openjdk-17-jdk-headless unzip` reported `17.0.21.1+2-1~24.04.1` and `6.0-28ubuntu4.1`; `java -version` and `javac -version` both reported 17.0.21.1.

Fresh SDK installation in Bash (the owner approved the standard SDK license). Checksum from Google's [repository metadata](https://dl.google.com/android/repository/repository2-1.xml). Use the three exports in each build shell; no global configuration required.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
(
  set -e
  cd "$(mktemp -d)"
  zip=commandlinetools-linux-17093898_latest.zip
  curl -fLsS "https://dl.google.com/android/repository/$zip" -o "$zip"
  echo "004febf4fc1c08a429c3a8bb9811ce5b48c69652  $zip" | sha1sum -c -
  unzip -q "$zip"
  mkdir -p "$ANDROID_HOME/cmdline-tools"
  test ! -e "$ANDROID_HOME/cmdline-tools/latest"
  mv -T cmdline-tools "$ANDROID_HOME/cmdline-tools/latest"
)
android --no-metrics --sdk="$ANDROID_HOME" sdk install 'platform-tools@37.0.3'
android --no-metrics --sdk="$ANDROID_HOME" sdk install 'platforms;android-36@2.0.0'
android --no-metrics --sdk="$ANDROID_HOME" sdk install 'build-tools;35.0.0'
```

The verified install used the same commands with unqualified `platform-tools` and `platforms;android-36` on the stable channel. The pins above identify the revisions installed. `sdkmanager --version` invoked Android CLI; use `android` directly.

| Check | Observed result |
|---|---|
| `android --no-metrics --version` | 1.1.17205650 |
| `android --no-metrics sdk list` | Platform-tools 37.0.3, API 36 revision 2, build-tools 35.0.0 |
| `cat "$ANDROID_HOME/cmdline-tools/latest/source.properties"` | Revision 24.0 (CLI list reports manually extracted directory as `unknown`) |
| `adb version` | 1.0.41, build 37.0.3-16887417 |
| `"$ANDROID_HOME/build-tools/35.0.0/aapt2" version` | 2.19-11948202 |
| `test -s "$ANDROID_HOME/platforms/android-36/android.jar"` | Passed |

The wrapper uses the official Gradle 8.13 binary distribution with its published SHA-256 checksum. Download and wrapper JAR checksums were verified against `services.gradle.org/distributions/`. The debug app targets API 36 and supports API 26 onward, including the owner's Android 11 (API 30) phone.

### Windows emulator verification

M0.5 used standalone Windows packages on the owner's secondary drive, without Windows Android Studio or a Windows build toolchain. Versions: SDK Emulator 37.3.10 (`emulator-windows_x64-16970787.zip`), platform-tools 37.0.3, and AOSP `system-images;android-30;default;x86_64` revision 11. Official Google repository and system-image metadata checksums matched before extraction. `emulator.exe -accel-check` reported WHPX usable. No virtualization configuration change was needed.

The workstation launcher `Start-Workout-Emulator.cmd` sits alongside `Sdk` and `avd` in the chosen Windows installation directory. It sets `ANDROID_HOME` to `Sdk`, `ANDROID_AVD_HOME` to `avd`, and starts `emulator.exe -avd Workout_API_30 -no-metrics`. The AVD uses 720×1280 at 320 dpi, two virtual cores and 2048 MiB RAM. Double-click the launcher for subsequent runs.

From the WSL repository root (set `adb` to the mounted Windows SDK's `platform-tools/adb.exe`):

```bash
"$adb" -e shell getprop sys.boot_completed   # 1
"$adb" -e shell getprop ro.build.version.sdk # 30
"$adb" -e install -r "$(wslpath -w "$PWD/app/build/outputs/apk/debug/app-debug.apk")"
"$adb" -e shell wm dismiss-keyguard
"$adb" -e shell am start -W -n dev.saviola.personalworkout/.MainActivity
```

Install returned `Success`, launch returned `Status: ok`. On the emulator, `uiautomator dump` and `input tap` verified the empty program list, exercise library, session history and Settings appearance controls; `input keyevent KEYCODE_BACK` returned to Programs.

### Physical phone verification

With one USB phone connected, use the same Windows ADB from WSL and `-d` to target the phone even when the emulator is running:

```bash
"$adb" -d get-state
"$adb" -d shell getprop ro.build.version.sdk
"$adb" -d install -r "$(wslpath -w "$PWD/app/build/outputs/apk/debug/app-debug.apk")"
"$adb" -d shell am start -W -n dev.saviola.personalworkout/.MainActivity
"$adb" -d shell pidof dev.saviola.personalworkout
```

Verified on Android 11 (API 30). USB debugging was authorized but installation initially returned `INSTALL_FAILED_USER_RESTRICTED`. After the owner enabled the phone's separate USB installation setting, the unchanged APK installed and cold-launched successfully.

## CI dependency resolution

Both GitHub builds pass `-I gradle/ci-repositories.gradle` to use the [Maven Central mirror hosted on Google Cloud Storage](https://storage-download.googleapis.com/maven-central/index.html) for Central dependencies, including plugin classpaths and Robolectric runtime jars. This avoids the repeated `429` responses from Central on hosted runner IPs. Google Maven and the Gradle Plugin Portal retain their configured roles. Use the same flag locally to reproduce CI resolution.

## Official references

- SDK tools and installation: https://developer.android.com/studio/intro/update
- SDK Manager: https://developer.android.com/tools/sdkmanager
- AGP release/compatibility: https://developer.android.com/build/releases/gradle-plugin
- JDK and Gradle: https://developer.android.com/build/jdks
- Android Debug Bridge: https://developer.android.com/tools/adb
- Emulator: https://developer.android.com/studio/run/emulator
- Hardware device: https://developer.android.com/studio/run/device
- WSL documentation: https://learn.microsoft.com/windows/wsl/
