<img src="fastlane/metadata/android/en-US/images/icon.png" width="84" alt="Screenshot CWM app icon" />

# Screenshot CWM

**4.2.0 • weaked**  
Screenshot Crop, Watermark.

[![License: MIT](https://img.shields.io/badge/License-MIT-348658.svg)](LICENSE)
[![Status](https://img.shields.io/badge/Status-Beta%20(WIP)-d97706.svg)](CHANGELOG.md)
[![Android](https://img.shields.io/badge/Android-8.0%2B-348658.svg)](app/build.gradle.kts)
[![Offline](https://img.shields.io/badge/Internet-Offline%20Only-348658.svg)](app/src/main/AndroidManifest.xml)
[![Releases](https://img.shields.io/github/v/release/ur-weaked/wSCWM?include_prereleases&color=348658)](https://github.com/ur-weaked/wSCWM/releases)

Automatically trim status bars and navigation bars from your screenshots, add an optional Image (.PNG) or Text watermark (single or repeating tile) or timestamp, and copy the finished image to your clipboard—all 100% offline.

> **Beta / Work in Progress:** This app is still in beta. Core features work offline day-to-day, and updates are released when fixes or improvements are needed.

## Download
Get the latest signed app installer from [**GitHub Releases**](https://github.com/ur-weaked/wSCWM/releases), or install and track updates directly with **Obtainium**. See [**What's New (CHANGELOG.md)**](CHANGELOG.md) for version history.

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.wscwm%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fur-weaked%252FwSCWM%2522%252C%2522author%2522%253A%2522ur-weaked%2522%252C%2522name%2522%253A%2522Screenshot%2520CWM%2522%257D">
  <img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54" />
</a>

## Screenshots

| Light Mode | *(No Live Preview)* | Dark Mode | *(With Live Preview)* |
| :---: | :---: | :---: | :---: |
| ![Light mode screenshot 1 without live preview](fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg) | ![Light mode screenshot 2 without live preview](fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg) | ![Dark mode screenshot 3 with live homescreen preview](fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg) | ![Dark mode screenshot 4 with live homescreen preview](fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg) |

## What It Does
- **Cleans up fullscreen & long scrolling screenshots:** Removes the top, bottom, left, or right edges you choose. Long scrolling screenshots work smoothly too—just scroll as long as you need, and it processes right after you finish saving.
- **Instant back-to-back captures:** Each new screenshot is processed right away as soon as it finishes saving (if multiple finish in the same instant, only the newest one is processed).
- **Leaves smaller screenshots untouched:** If you take a partial/small screenshot (smaller than your screen size), cropping is skipped automatically while still adding your watermark or timestamp and copying it.
- **Image (.PNG) & Text watermarks + Timestamp:** Hot-swap between a transparent PNG logo and a customizable monospace Text watermark (6 preset colors, shadow/outline, size, opacity, Single placement or Repeating diagonal tiles with rotation & spacing). Toggle **Add Timestamp** to stamp `ddMMMyy HH:mm` at Top/Bottom Center or append it straight onto your Text watermark.
- **Ready to paste + confirmation sound:** Copies the finished screenshot straight to your clipboard and plays a short sound by default when ready.
- **Stop, Start & Exit notification controls:** Tap the active notification anytime to open the app, tap **Stop** to pause monitoring without dismissing the notification (flipping it to **Start**), or tap **Exit** to stop the watcher and close the app cleanly.
- **100% offline:** Zero internet access, zero ads, and zero tracking. Everything stays on your phone.

## How to Use
1. **Allow permissions**  
   Grant **Notifications** and **Storage** permissions so the app can run and save screenshots.
2. **Select screenshot & folder**  
   Open **Screenshot Folder**, pick a fullscreen screenshot for the top live preview, and connect your Screenshots folder.
3. **Set crop settings**  
   Open **Crop Trim (4 Edges)**, set how much you want to trim from each side for Portrait and Landscape screenshots, then tap **Save**.
4. **Add a watermark or timestamp**  
   Open **Watermark** to pick an **Image (.PNG)** or customize a **Text** watermark, optionally toggle **Add Timestamp**, then tap **Save**.

Tap **Start Auto-Edit** at the bottom when you're ready.

> **Tip:** Set **App Battery Usage** to **Unrestricted** in Android Settings so Auto-Edit stays active.

## Advanced Options
Open **Advanced Options** for extra customization:
- **Remove Watermark Margin:** Places corner preset watermarks and timestamps flush against the cropped edge (works on both standard and long scrolling screenshots).
- **Play a sound after image is copied:** Enabled by default to chime after copying; automatically stays silent when your phone is on Silent or Vibrate.
- **Set Custom Screen Size:** Your phone's resolution is auto-detected by default so captures smaller than your screen skip cropping while fullscreen and long scrolling captures get cropped. Expand this section only if you want to set a custom width and height manually.

## Permissions & Privacy
| Permission | Why it is needed |
| --- | --- |
| **Photos & Media (Storage)** | Notices when a new screenshot finishes saving so it can be processed |
| **Notifications** | Keeps Auto-Edit active and gives you **Stop / Start**, **Exit**, and tap-to-open controls |
| **Screenshots Folder Access** | Saves the cropped/watermarked image back into the folder you choose |
| **Internet** | **Not used** — this app has no internet permission and never goes online |

<details>
<summary>For Developers &amp; F-Droid</summary>

- **Toolchain:** JDK 17, Gradle `8.10.2` ([gradle-wrapper.properties](gradle/wrapper/gradle-wrapper.properties)), Android Gradle Plugin `8.7.3`, Jetpack Compose (`compileSdk = 35`, `minSdk = 26`).
- **FOSS Clean:** Zero proprietary SDKs or Google Play Services dependencies; `dependenciesInfo` is disabled in [app/build.gradle.kts](app/build.gradle.kts) for F-Droid compatibility.
- **Store Metadata:** Fastlane listing files live under [fastlane/metadata/android/en-US](fastlane/metadata/android/en-US).

```bash
gradle assembleRelease
```

</details>

## License
MIT — see [LICENSE](LICENSE).
