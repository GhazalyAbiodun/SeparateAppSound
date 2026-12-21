<p align="center">
  <img src="docs/assets/banner.png" alt="Separate Sound" width="100%">
</p>

<p align="center">
  Route selected app audio to Bluetooth, AUX, or USB while keeping the rest of your phone on the speaker — <strong>no root required</strong>.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 12+">
  <img src="https://img.shields.io/badge/No%20Root-Shizuku-00ACC1?style=flat-square" alt="No Root Required (Shizuku)">
  <a href="https://github.com/GhazalyAbiodun/SeparateAppSound/releases"><img src="https://img.shields.io/badge/Release-Stable-16A34A?style=flat-square" alt="Stable"></a>
</p>

---

## What It Does

- **Multi-App Audio Routing:** Select one or more apps to play on **Bluetooth**, **3.5mm AUX**, or **USB-C** audio devices while the rest of your phone stays on the built-in speaker.
- **Standard & Phone First Modes:** Use **Standard** mode or switch to **Phone First** so side volume buttons control the phone speaker while only selected apps route to external audio.
- **Keep Alerts & Ringtone on Phone:** Route notifications, ringtones, and alarms to your phone speaker instead of the external speaker.
- **Stays Alive:** Routing runs in a foreground service and is restored after reboot, app updates, or if Android kills the privileged audio engine under memory pressure. Battery-optimization exemption can be enabled from Help/About.
- **Independent Volume Control:** Adjust separated app volume and phone speaker volume independently from the notification bar (`-10%` / `+10%`), main screen, or Quick Audio Switcher.
- **Quick Audio Switcher & Live Notifications:** Switch apps, toggle routing, and adjust live volumes from a floating panel, with **Auto**, **Live**, and **Standard** notification styles.
- **Update Alerts:** Optional automatic or manual update checks against GitHub Releases (Stable & Beta channels) with direct links to download or skip.

### Two installable apps

Both builds come from the same source and can be installed side by side:

| Build | Package | Best for |
| --- | --- | --- |
| **Separate Sound** | `io.github.ghazalyabiodun.separatesound` | Full feature set |
| **Separate Sound Lite** | `io.github.ghazalyabiodun.separatesoundlite` | Low-RAM devices; core Shizuku routing only |

Lite keeps the routing engine, foreground survival, and Quick Audio Switcher, but skips update checks, microphone selection, live/pill notifications, independent volume controls, and multi-profile app scans. Debug signing keys change each CI run, so uninstall the same build before updating it (the two packages do not conflict with each other).

### Beta / Experimental

- **Active Microphone Selection (Beta):** Choose between **Auto** and detected physical microphones (such as **Phone Mic (Back)**, **Phone Mic (Bottom)**, wired, or USB mics) directly from the app or quick panel. Selecting a phone or wired mic actively suppresses the Bluetooth headset SCO mic while keeping Bluetooth A2DP stereo output active. With **Calls & Recording** scope, the selected app also keeps playing on the connected external device during voice calls — including A2DP-only headsets and wired/USB audio, where no SCO device is present to hide (still in beta while testing across devices and games).

## Demo

<p align="center">
  <img src="docs/assets/demo.gif" width="260" alt="Quick Audio Switcher and Live Notification Demo">
</p>

## Screenshots

<table>
  <tr>
    <td align="center" width="50%">
      <strong>Home</strong><br>
      <img src="docs/assets/screenshots/home-dark.png" width="260" alt="Home">
    </td>
    <td align="center" width="50%">
      <strong>Choose Apps</strong><br>
      <img src="docs/assets/screenshots/apps-dark.png" width="260" alt="Choose Apps">
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <strong>Routing &amp; Controls</strong><br>
      <img src="docs/assets/screenshots/controls-dark.png" width="260" alt="Routing and Controls">
    </td>
    <td align="center" width="50%">
      <strong>Notification Settings</strong><br>
      <img src="docs/assets/screenshots/notifications-dark.png" width="260" alt="Notification Settings">
    </td>
  </tr>
  <tr>
    <td align="center" width="50%">
      <strong>Focus Notification</strong><br>
      <img src="docs/assets/screenshots/notification-focus.png" width="260" alt="Focus Notification">
    </td>
    <td align="center" width="50%">
      <strong>Notification Shade</strong><br>
      <img src="docs/assets/screenshots/notification-shade.png" width="260" alt="Notification Shade">
    </td>
  </tr>
</table>

<details>
<summary>Light Mode</summary>

<table>
  <tr>
    <td align="center" width="50%">
      <strong>Home</strong><br>
      <img src="docs/assets/screenshots/home-light.png" width="260" alt="Home Light">
    </td>
    <td align="center" width="50%">
      <strong>Choose Apps</strong><br>
      <img src="docs/assets/screenshots/apps-light.png" width="260" alt="Choose Apps Light">
    </td>
  </tr>
</table>

</details>

## Download

[![Download Latest APK](https://img.shields.io/github/v/release/GhazalyAbiodun/SeparateAppSound?style=flat-square&label=Download&color=16A34A)](https://github.com/GhazalyAbiodun/SeparateAppSound/releases/latest)

Get the latest APK from [Releases](https://github.com/GhazalyAbiodun/SeparateAppSound/releases/latest).

## Requirements

- Android **12+** (API 31+)
- [**Shizuku**](https://shizuku.rikka.app/) *(no root required)*

> Root is **not required**. All features work out of the box on non-rooted devices via Shizuku; Root (`su`) is only supported as an optional convenience if your phone happens to be rooted.

<details>
<summary>Technical Notes &amp; Building</summary>

- **Non-root first:** Powered by **Shizuku** (`Auto` uses Shizuku on standard non-rooted devices, and only uses `su` for convenience if root is already present).
- **External output scopes:** Supports **Bluetooth Only** or **BT + AUX / USB** (3.5mm AUX and USB-C audio).
- **Notification styles:** Supports **Auto**, **Live**, and **Standard**, plus optional app-icon-only mode.

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug assembleRelease
```

</details>

## Credits

Personal build based on the original [Separate App Sound](https://github.com/Ziadzero0/SeparateAppSound) by [@Ziadzero0](https://github.com/Ziadzero0). Thanks to the original author and to the [Shizuku](https://shizuku.rikka.app/) project.
