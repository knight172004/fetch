# Fetch

A video and audio downloader for Android, built fresh in Kotlin and Jetpack Compose. No browser: paste a link or share one to Fetch.

## What it does

- **Paste or share a link**: the home screen takes a pasted link, and any app's share sheet can send one to Fetch.
- **Download engine**: yt-dlp and ffmpeg run on the device, with Stable or Nightly engine updates and optional `cookies.txt` support for restricted links.
- **Format control**: video + audio merged, quality down to a chosen height, audio-only extraction (`M4A`, `MP3`, `OPUS`), subtitle and auto-caption selection, and playlist support (full playlist or single video).
- **AV1 guard**: if the phone has no AV1 decoder, AV1 streams are filtered out of the quality list instead of being handed to the hardware decoder.
- **Real queue**: every download is a persisted state machine (queued, fetching, running, paused, done, failed, stopped) with filter tabs, notification pause/cancel controls, and one-tap open/share for completed files.
- **Adaptive theme**: pure black dark mode and light mode following the system, with a floating bottom navigation bar.

## Build

The build runs on GitHub Actions (`.github/workflows/build.yml`) with JDK 17 and Gradle 8.10.2 on pushes and pull requests to `main`. Release builds use R8 shrinking and produce per-ABI APKs plus a universal APK. Signing material comes from repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); nothing secret lives in the tree.

## Licence

GPL-3.0. See `LICENSE`.
