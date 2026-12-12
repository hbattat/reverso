<div align="center">

<img src="docs/assets/reverso-logo.svg" width="88" height="88" alt="Reverso logo" />

# Reverso

**Flip backwards & mirrored videos the right way round inside any Android app — live, in-place, and without root.**

[![Android 14+](https://img.shields.io/badge/Android-14%2B%20(API%2034%2B)-22D3EE?style=flat-square&logo=android&logoColor=070B14)](https://developer.android.com/about/versions/14)
[![Offline](https://img.shields.io/badge/Privacy-100%25%20Offline-10B981?style=flat-square)](#privacy-by-architecture)
[![No Root](https://img.shields.io/badge/Root-Not%20Required-0891B2?style=flat-square)](#how-it-works)
[![License: MIT](https://img.shields.io/badge/License-MIT-94A3B8?style=flat-square)](LICENSE)
[![Release APK](https://img.shields.io/badge/Download-v1.0.1%20APK-38BDF8?style=flat-square)](https://github.com/hbattat/reverso/releases/latest)

</div>

---

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/01-ready-home.png" alt="Reverso home screen with framing presets" width="240" /><br/>
      <sub><b>Ready Home & Presets</b><br/>Live preview + visual framing</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/02-in-app-overlay.png" alt="In-app cropped unmirror overlay and docked capsule" width="240" /><br/>
      <sub><b>In-App Overlay Controls</b><br/>1-tap flip capsule & ⋯ menu</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/03-guided-setup-privacy.png" alt="First-time setup showing OS-enforced privacy guarantees" width="240" /><br/>
      <sub><b>Guided Offline Setup</b><br/>OS-enforced zero-read layer</sub>
    </td>
  </tr>
</table>

---

## Highlights

- **Fix mirrored feeds without downloading clips:** Unmirror selfie uploads and copyright-flipped videos right inside **TikTok, YouTube, Instagram Reels, Facebook**, or any browser.
- **Keep tapping & scrolling normally:** Uses Android's trusted accessibility overlay (`TYPE_ACCESSIBILITY_OVERLAY`) with `FLAG_NOT_TOUCHABLE`, so vertical feed swipes and play/pause taps pass straight through to the app underneath.
- **Flip only the video, not the UI:** Pick **Full Screen**, **Top 16:9 Player** (YouTube portrait with readable comments below), or drag/snap a custom **Feed Window** (`16:9` / `4:5` / `1:1`).
- **1-tap docked `[ ⇄ / ⋯ ]` edge capsule:** Toggle flipped vs. original view in a single tap, drag along either screen edge, or pin the **Quick Settings tile** to switch apps anytime.

---

## Install & Quick Start

> **[Download Signed APK (`v1.0.1`)](apk/reverso-v1.0.1.apk)** · **[GitHub Releases](https://github.com/hbattat/reverso/releases/latest)**

```bash
adb install -r apk/reverso-v1.0.1.apk
```

1. **Enable the touch-through layer once:** Open **Reverso** → **Enable Touch-Through Layer** → turn **Use Reverso** ON in Android Accessibility Settings. *(Android's edge shortcut is optional—leave it off if you only want Reverso's compact `[ ⇄ / ⋯ ]` capsule.)*
2. **Pick your video app:** Tap **Unmirror a Video App**, keep **"A single app"** selected in Android's prompt, and choose TikTok, YouTube, Instagram, etc.
3. **Toggle anytime:** Tap `⇄` to flip/unflip in 1 tap, tap `⋯` (or long-press `⇄`) to change framing presets or switch apps, or tap the **Reverso** Quick Settings tile when switching to another app.

---

## How It Works

- **No Hall-of-Mirrors loop:** Android 14+ Single-App `MediaProjection` captures only the target app's layer stack and automatically excludes Reverso's overlay window and system notifications.
- **Zero-copy horizontal mirror:** Renders the `VirtualDisplay` onto a hardware-accelerated `TextureView` transformed with `scaleX = -fitX` and clipped vertically to your selected crop band.
- **Touch pass-through on Android 12+:** Standard opaque `TYPE_APPLICATION_OVERLAY` windows drop pass-through touches to stop tapjacking; hosting the window via `AccessibilityService` (`TYPE_ACCESSIBILITY_OVERLAY`) is system-trusted so taps and scrolls flow cleanly underneath.

### Privacy by Architecture

Reverso declares **zero** network permissions (`INTERNET` is completely absent from [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml)) and sets `android:canRetrieveWindowContent="false"` in [`accessibility_service_config.xml`](app/src/main/res/xml/accessibility_service_config.xml)—so it cannot read screen text, keystrokes, or personal data, and nothing ever leaves your phone.

---

## Requirements & Limitations

- **Android 14+ (API 34+):** Requires OS support for Single-App Screen Sharing (`MediaProjectionConfig.createConfigForUserChoice()`).
- **Protected DRM content:** Apps using `FLAG_SECURE` (Netflix, Prime Video, etc.) block capture at the OS level and render black. Standard uploads on YouTube, TikTok, Reels, and Facebook work normally.

---

## Build & Test

Requires Android SDK Platform 35 and JDK 17 or JDK 21:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Optional release signing uses environment variables (`REVERSO_KEYSTORE_FILE`, `REVERSO_KEYSTORE_PASSWORD`, `REVERSO_KEY_ALIAS`, `REVERSO_KEY_PASSWORD`) in [`app/build.gradle.kts`](app/build.gradle.kts).
