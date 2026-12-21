# ARCHITECTURE.md — SeparateAppSound (upstream baseline reference)

> Analysis snapshot of upstream `Ziadzero0/SeparateAppSound` as originally read from this
> working copy. This document describes the **baseline**, not the current `my-version`
> branch. The personal fork has since been rebranded to
> `io.github.ghazalyabiodun.separatesound` ("Separate Sound"), builds a single universal
> debug APK on every `my-version` push, removed the HyperOS Island notification path, and
> added boot-restart / battery-optimization resilience.

## 1. What the app does (high level)

An Android app that routes selected apps' media audio to an external output (Bluetooth,
wired headset, or USB audio) while keeping other apps on the phone's built-in speaker.
It works without root by using **Shizuku** (preferred/default in practice); root (`su`)
is supported as an optional backend. Target: Android 12+ (minSdk 31, target/compile 36).

Core user-facing modes:
- **Standard** (`EXTERNAL_DEFAULT`): external device stays the system default; *non-selected*
  app UIDs are forced to the built-in speaker via an `AudioPolicy`.
- **Phone First** (`PHONE_DEFAULT`): phone speaker becomes the default for media (and
  optionally alerts); *only selected* app UIDs are forced to the external device via an
  `AudioPolicy`. Hardware volume buttons control the phone speaker.

## 2. Module / package layout

Single Gradle project (`settings.gradle.kts`: `rootProject.name = "SeparateAppSound"`,
includes `:hiddenapi`, `:app`).

```
app/                          # com.android.application (namespace/applicationId com.separatesound)
  src/main/
    aidl/com/separatesound/shizuku/   # IPC contract for Shizuku UserService
    java/com/separatesound/
      daemon/     # privileged engine running inside Shizuku/root process
      data/       # prefs, models, app lookup
      root/       # backend selection + root transport
      service/    # foreground service, notification, device/mic monitors
      shizuku/    # Shizuku transport + UserService
      ui/         # Jetpack Compose UI (Activity + screens/components/theme)
      update/     # GitHub Releases update checker
    res/          # strings, themes, drawables, mipmap icons
hiddenapi/                    # java-library of android.jar-hidden stubs (compileOnly)
.github/workflows/ci.yml      # build+test on push/PR to main
.github/workflows/release.yml # signed release on tag v* / workflow_dispatch
```

Key entry points:
- `ui/MainActivity.kt` — launcher activity (`singleTop`). Owns settings UI, permission
  prompts, Shizuku binder/permission listeners, starts/syncs service.
- `ui/QuickPanelActivity.kt` — translucent overlay (`singleInstance`, no recents) opened
  from QS tile / notification "Switch App" action for quick switching & volume.
- `service/SeparateSoundService.kt` — foreground `mediaPlayback` service; the real
  orchestrator (reconcile state, talk to daemon, publish notification/status).
- `service/SeparateSoundTileService.kt` — Quick Settings tile; opens QuickPanel.
- `daemon/AudioRoutingDaemon.kt` — privileged `main()` entry for the **root** backend
  (launched via `su` + `app_process`).
- `shizuku/ShizukuEngineService.kt` — privileged Shizuku `UserService` (Binder) entry
  for the **Shizuku** backend. Reuses the same `DaemonCommandEngine`.

## 3. Shizuku binding and permissions

### Manifest / permissions
`AndroidManifest.xml` declares:
- `INTERNET` (update check), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`,
  `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS` (Live Updates), `QUERY_ALL_PACKAGES`.
- Queries `moe.shizuku.privileged.api` package.
- `rikka.shizuku.ShizukuProvider` (exported, `INTERACT_ACROSS_USERS_FULL` permission,
  authority `${applicationId}.shizuku`, `multiprocess=false`).
- Foreground service `SeparateSoundService` (`mediaPlayback`), QS tile service
  (BIND_QUICK_SETTINGS_TILE), two activities.

### How Shizuku is used
- Dependency: `dev.rikka.shizuku:api:13.1.5` + `provider:13.1.5` (`app/build.gradle.kts`).
- `root/PrivilegeChecker.kt` resolves backend by mode (`AUTO`/`ROOT`/`SHIZUKU`):
  checks root via `RootChecker.isRootAvailable()` (`su -c id`), checks Shizuku binder
  (`Shizuku.pingBinder()`), installed package, and `Shizuku.checkSelfPermission()`.
  `requestShizukuPermission()` gates on binder/pre-v11 and requests code `10042`.
- `shizuku/ShizukuEngineClient.kt` (app-process side, implements `EngineTransport`):
  binds a Shizuku `UserService` (`Shizuku.bindUserService`) with args pointing at
  `ShizukuEngineService`, `daemon(false)`, process suffix `shizuku_audio`,
  tag `separate_sound_engine`, version = `BuildConfig.VERSION_CODE`. Registers a
  binder-death listener and a `ServiceConnection`; receives events via AIDL callback
  (`ISeparateSoundEngineCallback.onEvent(jsonLine)`), sends commands via
  `ISeparateSoundEngine.sendCommand(jsonLine)`. Stops by unbinding + `destroy()`.
- `shizuku/ShizukuEngineService.kt` (privileged process, extends AIDL Stub): resolves
  a system `Context` (`ActivityThread.systemMain().getSystemContext()`; for SHELL uid
  remaps to `com.android.shell` package context), constructs `DaemonCommandEngine`,
  emits `READY` on callback registration, executes commands on a single-thread executor,
  `destroy()` shuts engine down and `exitProcess(0)`.
- AIDL (`oneway` callback): `sendCommand(String)`, `registerCallback(...)`, `destroy()`.
  Transaction codes fixed (`destroy = 16777114` per Shizuku convention).

### Privilege model / identity
- Root backend: `AudioRoutingDaemon.main()` drops UID 0 → `SYSTEM_UID` (1000) via
  `Os.setuid/setgid` when possible (needed so `MODIFY_AUDIO_ROUTING` /
  `AttributionSource` match). Runs as `app_process` with app APK on CLASSPATH.
- Shizuku backend: runs as Shizuku-provided UID (typically 2000 ADB shell; 0 if Shizuku
  runs as root). `FocusController` explicitly refuses `setMultiAudioFocusEnabled` unless
  UID is 0 or SYSTEM (AOSP writes Settings with pkg="android" — throws for UID 2000).
- `PrivilegeChecker` exposes `ROOT_READY / SHIZUKU_READY / SHIZUKU_PERMISSION_REQUIRED /
  SHIZUKU_NOT_RUNNING / SHIZUKU_NOT_INSTALLED / UNAVAILABLE`.

## 4. How per-app audio routing is implemented

### Control plane (app ↔ privileged daemon)
- `service/SeparateSoundService` holds the "desired" config and reconciles on device
  changes / app changes / toggle: computes selected package UIDs (`AppRepository`),
  scans connected outputs (`BluetoothAudioMonitor`), resolves mic, then ensures a
  daemon is running and pushes config.
- Transport abstraction: `root/EngineTransport` (`start/sendCommand/stop/isRunning`).
  Implementations: `root/DaemonClient` (root, spawns `su -c exec env CLASSPATH=... 
  app_process ... AudioRoutingDaemon`, JSON lines over stdin/stdout) and
  `shizuku/ShizukuEngineClient` (AIDL binder).
- Wire protocol: newline-delimited JSON (`daemon/DaemonProtocol.kt`). Commands include
  `START/UPDATE_UIDS/STOP_ROUTING/SET_MIC/GET_VOLUMES/SET_VOLUME/GET_QUICK_APPS/PING/STOP`;
  events include `READY/APPLIED/VOLUMES/QUICK_APPS/MIC_APPLIED/STOPPED/PONG/ERROR`.
  Routing config carries UIDs, `direction`, external device type+address, and
  `routeAlertsToPhone`.

### Privileged engine (`daemon/DaemonCommandEngine`)
- Runs commands synchronously on a main looper `Handler` (`runOnMainSync` with latch).
- Owns: `AudioPolicyController`, `FocusController`, `MicPreferenceController`,
  `DeviceVolumeController`, `PerAppVolumeController`, `QuickStateCollector`.
- On START/UPDATE_UIDS: `policyController.startOrUpdate(...)`, syncs per-app volume
  targets, enables multi-audio-focus, emits `APPLIED`.
- On STOP_ROUTING/STOP/shutdown: unregisters policy, restores focus, restores per-app
  volumes, restores mic.

### The actual routing mechanism (`daemon/AudioPolicyController`)
Uses Android's dynamic audio routing APIs (reflection/hidden API):
- Builds an `AudioPolicy` (`android.media.audiopolicy.AudioPolicy/AudioMix/AudioMixingRule`)
  on the main looper. For each UID chunk (max 20 UIDs per mix, max 50 mixes = 1000 UIDs)
  it creates a mix with `ROUTE_FLAG_RENDER` routed to a specific `AudioDeviceInfo`.
- Registers via hidden `AudioManager.registerAudioPolicy` (accessed through
  `AudioManagerHidden` reflection wrapper; compiled against `:hiddenapi` stubs).
- **EXTERNAL_DEFAULT (Standard):** collect installed-app UIDs (excluding the selected
  app's UID(s), overlays/no-code packages handled) via `InstalledUidCollector` +
  `UidRoutingPlanner.selectTargetUids()`, then route those "everyone else" UIDs to the
  built-in speaker. External output remains the system default. Alerts included.
- **PHONE_DEFAULT (Phone First):** route only the *selected* app UIDs
  (`selectMatchingPackageUids`) to the chosen external sink device; constrain rule to
  `USAGE_MEDIA`/`USAGE_GAME`. Also calls `StrategyPreferenceController.applySpeakerDefaults()`
  to bind media (and optionally notification/ringtone/alarm/sonification) product
  strategies to the built-in speaker via hidden `AudioProductStrategy` /
  `setPreferredDeviceForStrategy` reflection, so phone speaker & hw buttons behave
  "normal". Alerts-to-phone is toggleable.
- Reacts to audio mode changes (`OnModeChangedListener`): pauses routing during
  call/communication modes (and when BT SCO suppression is active for mic routing) to
  avoid breaking calls; re-applies when normal. Emits state via `onRoutingStateChanged`.

### UID planning (`daemon/UidRoutingPlanner`)
- Defines app-UID range (`>=10000` per user range 100000), caps (20/mix, 50 mixes).
- `selectTargetUids` (Standard): builds aggregates per UID across packages/profiles,
  excludes selected/excluded UIDs and no-code/resource-overlay-only UIDs, prioritizes
  user apps, then launchable/running system apps, then other code-bearing system apps.
- `selectMatchingPackageUids` (Phone First): collects all app UIDs matching selected
  seed UIDs/packages (covers work/clone profiles).
- `InstalledUidCollector` enumerates packages across `UserManager` profiles (reflection
  `createContextAsUser`) and marks launchable/running/no-code/overlay flags.

### Volume control
- `DeviceVolumeController`: reads/writes per-device `STREAM_MUSIC` volume. Prefers
  `AudioManager.setStreamVolume` for the *active* output; uses hidden
  `IAudioService.setDeviceVolume` / `VolumeInfo` reflection for inactive devices
  (Android 13+). Also reads active-device types via `getDevicesForAttributes`.
- `PerAppVolumeController`: for Phone-First separated app (where external is not the
  default stream device), attenuates playback by setting `PlayerProxy.setVolume` (and
  optional OEM `IAudioService.setPlayerVolume`) on matching active playback configs
  (MEDIA/GAME/UNKNOWN) for target UIDs; listens to playback-config changes; restores to
  1.0 on stop/call suspend. Percent→gain uses quadratic curve.
- `SeparateSoundService` also reads/writes active stream volume directly in some
  fallback cases and tracks pending volume/seq to avoid stale daemon events.

### Other privileged behaviors
- `FocusController`: toggles `multi_audio_focus_enabled` (Settings/system + hidden
  `IAudioService.setMultiAudioFocusEnabled`) so multiple apps can play concurrently;
  only effective when UID is 0/1000.
- `MicPreferenceController`: (beta) sets preferred capture device per capture preset
  (media presets always; voice-communication only when scope ALL) via hidden
  `AudioManager.setPreferredDeviceForCapturePreset` / role APIs reflection; can suppress
  Bluetooth SCO input/output to keep a phone/wired mic active while preserving A2DP.
- `QuickStateCollector` / `QuickAppRanker`: daemon-side query of active playback
  sessions + foreground task to suggest quick-switch candidates.

## 5. Standard vs Phone First (summary)

| Aspect | Standard (`EXTERNAL_DEFAULT`) | Phone First (`PHONE_DEFAULT`) |
|---|---|---|
| System default media output | external device | phone speaker (via product-strategy binding) |
| Which UIDs get an AudioMix route | everyone else → speaker | selected app(s) → external device |
| Mix rule | UID-based (all usages) | UID + USAGE_MEDIA/GAME match |
| Volume buttons affect | external/default (system) | phone speaker |
| Alerts/ringtones/alarms | remain on external/default path | optionally forced to phone (`routeAlertsToPhone`) |
| Per-app separated volume | N/A (external is default stream) | `PerAppVolumeController` attenuates playback configs |
| Pause on call | yes (mode listener) | yes; per-app volume suspended/restored |

## 6. Volume control, Quick Panel, notifications

- **Service status model**: `data/AudioRouteState.kt` (`ServiceStatus` StateFlow in
  `SeparateSoundService` companion) exposes enabled/routing/mic/volumes/devices/errors.
- **Main UI**: `ui/MainActivity.kt` + `MainScreen.kt`/`MainScreenCards.kt`/
  `RoutingOptionsCard.kt`/`RouteOptionSelectors.kt` show status, app picker, routing
  mode, output scope, mic, privilege backend, notification style, volume controls,
  update banner; uses Compose Material3.
- **Volume UI**: `LiveVolumeSlidersSection` (in `RouteOptionSelectors.kt`) shows speaker
  and/or external sliders depending on support; service exposes `setDeviceVolume()`.
  Notification action buttons provide −10% / +10% (`ServiceNotificationController`).
- **Quick Panel**: `QuickPanelActivity` (translucent theme) + `QuickPanelContent.kt`;
  quick-candidates from daemon (`GET_QUICK_APPS`), toggle routing, switch app, set
  routing direction/output/mic, live volume sliders. Launched from tile and notif action.
- **QS tile**: `SeparateSoundTileService` shows active/off/waiting/paused state; click
  opens QuickPanel.
- **Foreground notification**: `ServiceNotificationController` builds persistent notif
  (channel `separate_sound_channel` / live channel). Actions: volume down/up + stop (or
  panel+stop when no volume controls). Supports icon-as-app or own icon, anonymous text
  mode. Uses `NotificationCompat.ProgressStyle` for Live Update mode, BigText otherwise.
- **Notification capabilities**: `NotificationCapabilitiesHelper` detects promotable/live
  updates (Android 16+/SDK 36 `canPostPromotedNotifications`) and HyperOS focus support
  (see §7). `NotificationDisplayMode`: AUTO/HYPER_ISLAND/LIVE_UPDATE/STANDARD.

## 7. Device-specific code (HyperOS Island / Live Update) and isolation

HyperOS/Xiaomi-specific behavior is **mostly isolated** but leaks into a few shared types:

Isolated modules:
- `service/HyperIslandPayloadBuilder.kt` — builds `miui.focus.param` JSON (param_v2 /
  param_island / progressInfo / textButton/actions/pics bundles) and decorates a
  `Notification` with Xiaomi extras. Pure builder/decoration; no runtime side effects
  beyond notification extras.
- `service/NotificationCapabilitiesHelper.kt` — detects Xiaomi family (`Build.MANUFACTURER/
  BRAND`), reads `persist.sys.feature.island` and `notification_focus_protocol` via
  `SystemProperties` reflection, queries `content://miui.statusbar.notification.public`
  `canShowFocus`, detects HyperOS Live-bridge (OS version/incremental parsing). Also
  opens promotion/app notification settings.

Leakage / coupling points (must be handled when "removing/isolating"):
- `data/AudioRouteState.kt`: `NotificationDisplayMode.HYPER_ISLAND`, capability fields
  `supportsHyperIsland/hyperIslandProtocol/hyperIslandGranted`, and `resolveEffectiveMode()`
  contain HyperOS-priority logic.
- `service/ServiceNotificationController.kt`: branches on `HYPER_ISLAND` and calls
  `HyperIslandPayloadBuilder.decorateAsHyperIsland(...)`.
- `ui/RouteOptionSelectors.kt` / strings: exposes "Island" style labels/descriptions.
- `res/values/strings.xml`: HyperOS/Dynamic Island/Focus strings.
- No Xiaomi SDK dependency; all via reflection/Bundle/JSON — safe to keep inert on
  non-Xiaomi devices, but "remove/isolate" means removing the mode/strings/branches or
  gating behind a clean capability boundary.

## 8. Build setup

- **Gradle**: AGP `9.5.2` (`com.android.application`, root `build.gradle.kts`), Kotlin
  compose plugin `2.2.10` (`org.jetbrains.kotlin.plugin.compose`), Gradle wrapper
  `9.1.0-bin` (`gradle-wrapper.properties`). Repositories: google/mavenCentral
  (pluginManagement + dependencyResolution FAIL_ON_PROJECT_REPOS).
- **SDK/Java**: compileSdk 36, targetSdk 36, minSdk 31, Java/Kotlin target 17.
  `androidResources.localeFilters += "en"`. NDK abiFilters `arm64-v8a, armeabi-v7a`.
- **App versioning**: `versionCode`/`versionName` from Gradle properties
  (`-PversionCode/-PversionName`) with defaults `100199` / `"1.0.1"`.
- **Signing**: release signing reads `RELEASE_KEYSTORE_PATH/_PASSWORD/_ALIAS/_KEY_PASSWORD`
  env vars or `keystore.properties`; falls back to unsigned/null signing if absent.
- **Build features**: compose=true, buildConfig=true, aidl=true. minify+shrink on
  release with `proguard-android-optimize.txt` + `app/proguard-rules.pro`.
- **Dependencies** (notable): `:hiddenapi` (compileOnly), `androidx.core:core-ktx:1.17.0`,
  `activity-compose:1.12.4`, `dev.rikka.shizuku:api|provider:13.1.5`,
  Compose BOM `2026.01.00` (ui/foundation/material3/material-icons-core). Test: junit4,
  org.json.
- **:hiddenapi**: `java-library`, compileOnly against `android-36` android.jar (resolved
  from local.properties `sdk.dir` / `ANDROID_HOME` / hardcoded termux path). Provides
  stubs for `android.app.ActivityThread` / `ContextImpl` (and used so daemon can access
  hidden framework APIs at compile time).
- **Proguard**: keeps daemon main, Shizuku UserService, AIDL classes, Shizuku runtime;
  `-dontwarn` hidden framework classes.

### CI / workflows
- `.github/workflows/ci.yml` ("Android CI"): triggers on `push` to `main` and
  `pull_request` to `main`. JDK 21 (temurin), `gradle/actions/setup-gradle@v4`,
  runs `./gradlew testDebugUnitTest --no-daemon` then `assembleDebug --no-daemon`,
  uploads `app/build/outputs/apk/debug/*.apk` artifact (`separate-app-sound-ci-debug`).
- `.github/workflows/release.yml` ("Release & Beta Build"): triggers on tag `v*` or
  manual dispatch (version_name + channel). Computes version/code, decodes keystore from
  `RELEASE_KEYSTORE_BASE64`, runs tests, builds signed `assembleRelease`, verifies with
  `apksigner`, publishes GitHub Release with APK + SHA256SUMS. Requires signing secrets.
- **No workflow currently builds on a `my-version` branch.** No workflow produces a
  debug APK artifact on every push to `my-version` (CI is main-only).

## 9. Known limitations / fragile spots (from code)

- **Hidden/private API dependence (fragile across OEMs/Android versions):**
  `AudioPolicy` registration, `AudioProductStrategy` preference APIs, capture-preset
  preferred-device APIs, `IAudioService` device/stream volume + setPlayerVolume,
  `ServiceManager`, `ActivityThread.systemMain()`, playback-config reflection,
  `SystemProperties` reads. Many calls are guarded with `runCatching`/null, but behavior
  varies by ROM.
- **UID routing cap:** 1000 UIDs max (50 mixes × 20 UIDs). `UidRoutingPlanner` prioritizes
  but may omit lower-priority apps on very large installs.
- **Multi-audio-focus:** only enabled for UID 0/1000 (`FocusController`); under Shizuku
  UID 2000 it is skipped (documented in code/UI). Concurrent playback depends on ROM.
- **Phone-First per-app volume:** relies on `PlayerProxy.setVolume`/OEM audio service
  hooks; can be device-dependent. Falls back/guards when reflection unavailable.
- **Mic control is beta:** suppressing BT SCO while keeping A2DP is inherently racy /
  device-specific; depends on hidden audio-system role APIs.
- **Call/mode handling:** routing pauses on non-normal audio mode; there is coordination
  between mic suppression and routing pause (`isBtScoSuppressedProvider`).
- **Shizuku process lifecycle:** UserService process exits via `exitProcess(0)` on destroy;
  binder death/disconnect paths must be handled (client does). Versioning couples
  UserService to `BuildConfig.VERSION_CODE`.
- **Package visibility:** uses `QUERY_ALL_PACKAGES` (broad) to list/resolve apps.
- **Update checker** points to original repo (`Ziadzero0/SeparateAppSound`) and uses
  network; hardcoded URLs in `UpdateConfig`.
- **Hardcoded package strings:** manifest/provider authority uses `${applicationId}` but
  source package/name `com.separatesound` is pervasive (package dirs, AIDL package,
  ComponentName refs, proguard keep rules, daemon process name, notification channel ids
  are fine as runtime strings but package refs are structural).
- **Resource naming:** theme/style names `Theme.SeparateAppSound*`, splash colors, string
  `app_name` etc., and launcher icon assets. Renaming package requires moving Kotlin/AIDL
  dirs + updating package declarations/imports + manifest/service/component refs + proguard.
- **No instrumentation/UI tests visible** (only junit4 + org.json unit-test deps; workflow
  runs `testDebugUnitTest`).
- **Gradle/AGP very new:** AGP 9.5.2 / Gradle 9.1.0 / Compose BOM 2026.01.00 — CI must use
  matching JDK (21) and compatible Android SDK; local builds not possible in Termux (no SDK).
- **:hiddenapi hardcoded fallback SDK path** (`/data/user/0/com.agy/files/android-sdk`) is
  harmless in CI if `ANDROID_HOME`/local.properties set, but worth noting.
- **Release workflow assumes signing secrets**; debug CI does not. For a personal fork,
  debug-apk-on-push is the safe target.

## 10. Files most relevant to the planned fork

Rename/identity touch points: `settings.gradle.kts` (rootProject.name only, optional),
`app/build.gradle.kts` (`namespace`, `applicationId`), `AndroidManifest.xml` (package-refs
implicit via namespace; theme names/labels), all Kotlin `package`/`import` lines under
`app/src/main/java/com/separatesound/**`, AIDL dir + `package` lines, `proguard-rules.pro`,
`res/values*/themes.xml` style names, strings (`app_name`), `UpdateConfig` URLs,
`README.md`/assets (optional), launcher icon resources.

HyperOS isolation touch points: `data/AudioRouteState.kt`, `service/NotificationCapabilitiesHelper.kt`,
`service/HyperIslandPayloadBuilder.kt`, `service/ServiceNotificationController.kt`,
`ui/RouteOptionSelectors.kt` (or wherever notification style selector is), `ui/MainScreen*`,
`res/values/strings.xml` (island strings).

CI touch point: `.github/workflows/ci.yml` (add `my-version` branch trigger, keep debug
APK artifact) — or a dedicated workflow; must not require signing secrets.
