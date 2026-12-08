# Android 17 / API 37 adaptation

## Build configuration

| Item | Value |
| --- | --- |
| Local / Google target SDK | 37 |
| App compile SDK | 37, read from the selected channel configuration |
| music-source / metrics compile SDK | 37 |
| Minimum SDK | 26 (unchanged) |
| Android Gradle plugin | 9.3.2 |
| Gradle | 9.5.0 |
| Java source / bytecode | 17 (unchanged) |

`metrics` is currently not included in `settings.gradle.kts`; its build file is
updated so it does not retain the old SDK when re-enabled. Library modules do not
declare their own target SDK; runtime behavior follows the host application.

Local builds enable **LocalDebug only** by default. The production Google Glass
delivery is configured as `streamrelease:1.0.0`. Following explicit user authorization
on 2026-12-08, the release workflow sets `ORG_GRADLE_PROJECT_enableGoogleRelease=true`
to enable GoogleRelease; GoogleDebug and LocalRelease remain disabled.

AGP 9 supports API 37. `android.builtInKotlin=false` and `android.newDsl=false`
preserve the existing external Kotlin plugin and DSL during this migration. These
are temporary compatibility settings, not opt-outs from Android 17 runtime behavior.
The legacy `proguard-android.txt` default has been replaced; the existing
`android.release.optimizeEnabled=false` option now uses `proguard-no-optimize.pro`.

The release workflow explicitly installs `platforms;android-37.0` and AGP's default
`build-tools;36.0.0`. The Gradle distribution checksum matches the existing 9.5.0
configuration in the local IAA_AIClean and Junk-Cleaner-Launcher projects.

## Host code review and changes

- Navigation uses AndroidX Navigation Compose / BackHandler, not legacy
  `Activity.onBackPressed()` overrides.
- Edge-to-edge is already enabled. The app now reserves horizontal safe-drawing
  insets for side navigation bars and display cutouts; screens retain their own
  top and bottom inset handling.
- Android 17 ignores portrait restrictions on large screens. The player now
  scrolls when its available height is below 600 dp, keeping its playback controls
  reachable in short landscape and split-screen windows.
- Background playback already uses Media3 MediaSessionService with the
  `mediaPlayback` foreground service type and its required manifest permissions.
- Audio access already selects READ_MEDIA_AUDIO on Android 13+ and uses MediaStore
  content URIs and system delete consent. No new media permission is added.
- Reviewed host sources contain no LAN discovery, direct Bluetooth socket access,
  reflection into MessageQueue, static-final field modification, or AppWidget
  RemoteViews updates. Android 17 changes to those features require separate
  review of the closed-source Glass SDK and its transitive dependencies.

## Validation status and follow-up

Configuration and source checks completed. **Compilation, unit tests, lint, and
device behavior are not yet verified.** Gradle 9.5.0 could not start its build in
the current execution sandbox: FileLockContentionHandler failed with
`java.net.SocketException: Operation not permitted`, even using a writable
temporary Gradle user home.

Run in a local terminal with Gradle cache and ADB access:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:assembleLocalDebug :app:testLocalDebugUnitTest :app:lintLocalDebug
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew :app:installLocalDebug
```

Before release, verify on an API 37 phone and large-screen emulator:

1. Launcher cold start, default-home setup, return from HOME, and SDK initialization.
2. Gesture and button Back navigation, selection cancellation, and modal dismissal.
3. Player portrait/landscape and split screen, including seek, queue, and sleep timer.
4. Playback with screen locked, notification controls, and Bluetooth controls.
5. Local audio permission grant/denial, playlist creation, and file deletion consent.
6. Online catalog requests, playback URLs, remote config, attribution, and SDK ads.

## References

- https://developer.android.com/build/releases/agp-9-3-0-release-notes
- https://developer.android.com/build/migrate-to-built-in-kotlin
- https://developer.android.com/about/versions/16/behavior-changes-16
- https://developer.android.com/about/versions/17/behavior-changes-17
- https://developer.android.com/about/versions/17/behavior-changes-all
