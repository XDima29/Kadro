<div align="center">

![Kadro Banner](assets/banner.svg)

<p>
  <a href="README.md"><strong>🇬🇧 English</strong></a>
  &nbsp;•&nbsp;
  <a href="README.ru.md">🇷🇺 Русская версия</a>
  &nbsp;•&nbsp;
  <a href="https://xdima29.github.io/Kadro/en/">🌐 App Landing Page</a>
</p>

<p>
  <a href="https://github.com/XDima29/Kadro/releases/latest">
    <img src="https://img.shields.io/github/v/release/XDima29/Kadro?style=for-the-badge&color=E53935&label=Download%20APK" alt="Latest Release" />
  </a>
  <a href="https://github.com/XDima29/Kadro/releases">
    <img src="https://img.shields.io/github/downloads/XDima29/Kadro/total?style=for-the-badge&color=2E7D32&label=Downloads" alt="Downloads" />
  </a>
  <a href="https://github.com/XDima29/Kadro/actions/workflows/android.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/XDima29/Kadro/android.yml?style=for-the-badge&label=Android%20CI" alt="Android CI" />
  </a>
  <a href="https://yoomoney.ru/fundraise/1M61LK5DNBM.261215">
    <img src="https://img.shields.io/badge/Support-YooMoney-8B3FFD?style=for-the-badge" alt="Support via YooMoney" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="MIT License" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Engine-yt--dlp%20%2B%20FFmpeg-E53935?style=flat-square" alt="yt-dlp + FFmpeg" />
</p>

**A clean, native Android app to download YouTube videos and audio with exact quality selection.**

</div>

---

## 📥 Download

Get the ready-to-install APK from the **[Releases page](https://github.com/XDima29/Kadro/releases/latest)**:

| Build | Best For | Notes |
| :--- | :--- | :--- |
| **`Kadro-v1.1.0-arm64-v8a.apk`** ⭐ | Almost all modern Android phones | Recommended — smaller download size (~70 MB) |
| **`Kadro-v1.1.0-universal.apk`** | Older 32-bit devices & x86_64 emulators | Includes `arm64-v8a`, `armeabi-v7a`, and `x86_64` |

> **First launch tip:** Allow a few seconds on the very first run while `yt-dlp` and `FFmpeg` unpack into app storage.

---

## ✨ Features

- **Exact Quality Selection (`144p` → `4K HDR`)** — Fetches every real format available for the specific YouTube video, showing resolution, FPS (`30`/`60`), HDR badge, codecs (`H.264`, `VP9`, `AV1`), and estimated total file size.
- **Automatic Video + Audio Muxing (`FFmpeg`)** — YouTube serves 1080p, 1440p, and 4K video without audio; Kadro automatically merges the best audio stream into a universally playable `.mp4`.
- **Audio Track / Language Selection** — Detects multi-language YouTube audio tracks (original & dubbed), lets you pick the exact audio language, and recalculates file size automatically.
- **Chapter / Timestamp Splitting** — If a video contains chapters (timestamps), toggle chapter splitting to select specific clips and save them into a dedicated subfolder (`Downloads/Kadro/<Video Title>/`).
- **Audio-Only Downloads** — Dedicated tab to save native audio streams (`M4A` / `WEBM` Opus) or convert directly to **`MP3 192 kbps`** via FFmpeg.
- **Share Directly from YouTube** — Tap **Share → Kadro** inside the YouTube app to automatically load the link and fetch available qualities.
- **Background Foreground Service** — Downloads keep running smoothly when you switch apps, with live percentage, speed, ETA, and a **Cancel** button in the notification shade.
- **Saved to `Downloads/Kadro`** — Uses Android `MediaStore` so downloaded videos and audio immediately appear in your Gallery and Files app.
- **One-Tap `yt-dlp` Updater** — Refresh the embedded `yt-dlp` engine inside the app anytime YouTube updates its streaming backend.
- **Download History** — Keep track of downloaded files with quick **Open** and **Share** actions.
- **Theme Studio & Material 3 UI** — 4 theme modes (System, Light, Dark, pure **AMOLED Black**), 6 curated color palettes + **Material You** dynamic colors on Android 12+.

---

## 🚀 How to Use

1. Open **Kadro** and paste a YouTube link (or use **Share → Kadro** directly from YouTube).
2. Tap **Получить качества** (Fetch qualities) to view the video preview and all available resolutions.
3. Choose **Video** or **Audio Only**, select your desired quality, and tap **Download**.
4. Find your saved files in **`Downloads/Kadro`** or under the **Загрузки** (History) tab.

---

## 🛠 Tech Stack & Architecture

| Layer | Technology |
| :--- | :--- |
| Language & UI | Kotlin 2.2, Jetpack Compose, Material 3 |
| Media Engine | [`youtubedl-android`](https://github.com/junkfood02/youtubedl-android) (`yt-dlp` + `FFmpeg` + `QuickJS`) |
| Background Work | Foreground `Service` (`dataSync`) + Coroutines / `StateFlow` |
| Storage | Android `MediaStore.Downloads` (API 29+) & `FileProvider` fallback |
| Image Loading | Coil (`coil-compose`) |
| Build System | Gradle 9.1, Android Gradle Plugin 9.0, `compileSdk 36`, `minSdk 26` |

### Project Structure

```text
app/src/main/java/com/kadro/
├── MainActivity.kt                  # Edge-to-edge activity, permissions & ACTION_SEND handler
├── KadroApplication.kt              # Async yt-dlp / FFmpeg initialization & in-app updater
├── engine/
│   └── YouTubeEngine.kt             # Format extraction, smart deduplication & download runner
├── download/
│   ├── DownloadCoordinator.kt       # Shared download state & task coordination
│   └── DownloadService.kt           # Foreground service with live progress notifications
├── storage/
│   ├── MediaSaver.kt                # MediaStore saving to Downloads/Kadro
│   └── HistoryStore.kt              # Persistent download history
├── model/
│   └── VideoModels.kt               # Domain models & UI states
└── ui/
    ├── MainViewModel.kt             # Screen state management
    ├── KadroScreen.kt            # Compose UI (Downloader + History tabs)
    ├── Formatters.kt                # Duration, file size & date formatters
    └── theme/Theme.kt               # Material 3 light & dark color schemes
```

---

## 🔨 Build from Source

### Prerequisites
- **JDK 17–25**
- **Android SDK 36** (`platforms;android-36`, `build-tools;36.0.0`)

### Build Commands

```bash
git clone https://github.com/XDima29/Kadro.git
cd Kadro

# Build universal APK (arm64-v8a, armeabi-v7a, x86_64)
./gradlew assembleDebug

# Or build a compact arm64-v8a APK for modern Android phones
./gradlew assembleDebug -Pabi=arm64
```

The output APK will be placed at `app/build/outputs/apk/debug/app-debug.apk`.

---

## ❤️ Support the Project

Kadro is free, open source, and completely ad-free. If the app helps you, you can support its development:

- 💜 **[Donate via YooMoney](https://yoomoney.ru/fundraise/1M61LK5DNBM.261215)**
- ⭐ **Star this repository** on GitHub to help others discover it

---

## ⚠️ Disclaimer

Kadro is intended for personal, educational, and offline archival use only. Please respect YouTube's Terms of Service and content creators' copyrights.

## 📄 License

Distributed under the **MIT License**. See [LICENSE](LICENSE) for more information.
