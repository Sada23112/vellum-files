# Vellum Files

An ultra-lightweight, ad-free local Android file manager designed to replace **Google Files** — built inside the shared **Vellum** brushed-mineral glassmorphism suite.

- **Stack:** Pure native Kotlin + Android Views (`core-ktx` + `recyclerview` only — zero ads, zero cloud upsell, zero internet permission, zero background services)
- **Target:** Android 9+ (`minSdk 28`, `targetSdk 36`), tuned for 4 GB RAM devices

## Features

- **Clean Category Bento (Option 1):** Top internal storage segmented bar + 2×3 frosted category grid (`Downloads`, `PDFs / Docs`, `Images`, `Videos`, `Audio`, `APKs`), compact `Recent files` card, and floating `Search files...` dock.
- **Full Directory & Category Browser:** Sort by `Date` / `Size` / `Name`, create new folders (`+ Dir`), instant live search, rename, delete, share, file details, and multi-select batch Share/Delete.
- **Zero-Bloat Opening:** Opens PDFs, images, videos, audio, and APKs safely through Android `FileProvider` URIs.
- **100% Local Privacy:** Zero internet permission — your files never leave your phone.

## Build & Install

```bash
gradle assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```
