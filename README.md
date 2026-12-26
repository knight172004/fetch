# Fetch

A video and audio downloader for Android, built fresh in Kotlin and Jetpack Compose. No browser: paste a link or share one to Fetch.

## What it does

- **Paste or share a link**: the home screen takes a pasted link, and any app's share sheet can send one to Fetch.
- **Download engine**: yt-dlp and ffmpeg run on the device, so thousands of sites work without a server.
- **Format control**: video + audio merged, quality down to a chosen height, audio-only extraction, subtitle and auto-caption choice, playlist support.
- **AV1 guard**: if the phone has no AV1 decoder, AV1 streams are filtered out of the quality list instead of being handed to the hardware decoder.
- **Real queue**: every download is a persisted state machine (queued, fetching, running, paused, done, failed, stopped). If Android kills the process, work returns to the queue and resumes with the partial file kept.
- **Pure black theme** that follows the system, floating bars that move out of the way while you scroll.

## Build

The build runs on GitHub Actions (`.github/workflows/build.yml`) with JDK 17 and Gradle 8.10.2. Every push to `main` produces signed per-ABI APKs plus a universal APK. Signing material comes from repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`); nothing secret lives in the tree.

## Licence

GPL-3.0. See `LICENSE`.
