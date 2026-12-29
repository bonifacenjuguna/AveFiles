<div align="center">

# AveFiles

**Manage, access and experience your files.**<br>
A private Android file manager with built-in media tools.

![Android](https://img.shields.io/badge/Android-app-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Privacy](https://img.shields.io/badge/internet%20permission-none-2ea44f)

Current version: 1.75.11-alpha

[Features](#features) · [Install](#install) · [Build](#build) · [Privacy](#privacy) · [Roadmap](ROADMAP.md)

</div>

## Features

| | |
|---|---|
| **Files** | Browse, copy, move, batch rename, compare, search by name, type, size or day, make and open ZIPs, trash with undo |
| **Transfer** | Phone, memory card and USB drive: check first, skip duplicates, verified move, two-way sync, routines |
| **Tags** | Coloured tags for files and folders, saved searches and search filters |
| **Folder rules** | Sort files by type, name, size or age, with preview and undo |
| **Storage** | Swipe clean-up, folder sizes, clean-up, duplicates, organise Downloads, apps, home screen widget |
| **Privacy** | Vault, app lock, hidden files, remove hidden photo details |
| **Viewers** | Pictures, documents, Markdown and web pages |
| **Players** | Audio with playlists and equalizer, video with subtitles |
| **Editors** | Photo, audio, video and text |
| **Tools** | Resize and convert pictures, make PDFs |

## Languages

English (United Kingdom) · English (United States) · 简体中文 · हिन्दी · বাংলা · Português (Brasil) · Español · Bahasa Indonesia · Русский · Türkçe

Want to add one? See the [translation guide](docs/TRANSLATING.md).

## Install

1. Open **Actions** and choose the latest **CI** run.
2. Download **AveFiles-debug-apk** and unzip it.
3. Install the APK on your phone.

> Each CI run signs with a new debug key, so uninstall the older debug build first.
> Uninstalling erases everything in the vault, so move those files out before you do.

## Build

You need JDK 17 and the Android SDK. See [setup](docs/SETUP.md).

```powershell
.\gradlew.bat projectChecks :core:test :app:lintDebug :app:assembleDebug
```

## Project layout

| Path | Contents |
|---|---|
| `core/` | Plain Kotlin logic and tests |
| `app/` | Android app in Jetpack Compose |
| `docs/` | Product, architecture, setup, quality and hand-off |
| `tools/` | Translation checks |
| `.github/` | CI, releases and dependency updates |

## Privacy

No internet permission, no analytics, no ads. The build fails if a new permission appears without being approved.

## Licence

No licence has been chosen yet, so all rights are reserved by the author.
