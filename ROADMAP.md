# AveFiles Roadmap

Current version: 1.73.6
Last reviewed: 2026-12-24 (from the source code; not compiled or run)

`[x]` in the code  ·  `[~]` partly done or not reachable  ·  `[ ]` not started

- [x] 1.73.6: Home spacing and dock fix (not compiled or tested)
- [x] 1.73.5: drive tiles on Home, two to a row (not compiled or tested)
- [x] 1.73.4: copy, move, delete, ZIP and exports keep running in the background (not compiled or tested)
- [x] 1.73.3: smart search, folder sizes in headers, transfer fixes (not compiled or tested)
- [x] 1.73.2: Transfer translation review and polish (not compiled or tested)

Milestones name **what** gets built. The app version (in `app/build.gradle.kts`) counts **releases**. They are no longer the same number.

## You are here

The core file manager is largely written. A UI redesign followed, and it is the look to keep. Audio is written; 1.18.0 needs CI and a phone test.

## 1.72.1
- [x] Swipe clean-up fixes from a code review (needs CI and phone test)

## 1.72.0
- [x] White Export button, one centred level pill (needs CI and phone test)

## 1.71.1
- [x] Flat video editor play button, no pill on delete sheets (needs CI and phone test)

## 1.71.0
- [x] Smarter delete sheet, neutral delete colours, separate Open icon (needs CI and phone test)

## 1.70.1
- [x] Swipe clean-up final touches (needs CI and phone test)

## 1.70.0
- [x] Swipe clean-up: skip, sort order, kept memory, transitions (needs CI, phone test and native review)

## 1.69.0
- [x] Swipe clean-up (needs CI, phone test and native review)

## 1.68.0
- [x] Tags and saved searches (needs CI, phone test and native review)

## 1.64.2
- [x] Every fix checked against every language (needs CI, phone test and native review)

## 1.64.1
- [x] Deep check of Turkish and hidden states (needs CI, phone test and native review)

## 1.64.0
- [x] Turkish (needs CI, phone test and native review)

## 1.63.3
- [x] Errors in all finished languages (needs CI, phone test and native review)

## 1.63.2
- [x] Russian files: old subtitle and ZIP encodings, ё in search and sorting (needs CI and phone test)

## 1.63.1
- [x] Deep check of Russian and units in every language (needs CI, phone test and native review)

## 1.63.0
- [x] Russian (needs CI, phone test and native review)

## 1.62.1
- [x] Full review of every translation and the code that joins it (needs CI, phone test and native review)

## 1.62.0
- [x] Indonesian, typed words on the video timeline and decimal marks (needs CI, phone test and native review)

## 1.61.0
- [x] Spanish, and fixes found in the earlier languages (needs CI, phone test and native review)

## 1.60.3
- [x] Widget follows a phone language change (needs CI and phone test)

## 1.60.2
- [x] Translate rare file names (needs CI and phone test)

## 1.60.1
- [x] Portuguese review against earlier translation mistakes (needs CI and phone test)

## 1.60.0
- [x] Portuguese (Brazil) (needs CI, phone test and native review)

## 1.59.2
- [x] Translation audit, extra checks and notes for future languages (needs CI and phone test)

## 1.31.0
- [x] Vault intro, password, lock page and reset
- [x] Vault: move files in and out, encrypted, in private app storage (needs CI and phone test)
- [x] Vault: slow down repeated wrong passwords
- [ ] Vault: keep long moves alive in the background (foreground service)
- [x] Vault: block screenshots inside the unlocked vault (needs phone test)

## 1.30.0
- [x] Sort options, action sheets, ZIP view and extract, playlist redesign, selection marks, Browse header
- [ ] CI green and phone test of the 1.30.0 changes
- [ ] RAR and 7z (needs a library; owner to decide)

## UI rule

**The current UI is approved. Keep it.** Where [docs/PRODUCT.md](docs/PRODUCT.md) section 6 differs, the current app wins. Do not change the look, layout or motion unless the owner asks.

## Next steps, in order

### Step 1: Confirm the build
- [ ] CI is green (projectChecks, core tests, lint, APK)
- [ ] Install on the phone and run the checklist in [docs/QUALITY.md](docs/QUALITY.md)

### Step 2: Phone test Audio and Video, then Image viewer (milestone 10)

## Not reachable in the current UI (leave unless the owner asks)

- Type filter, Recent files page, accent colors, launch animation, System theme

## Overview

| # | Milestone | State |
|---|---|---|
| 1 | App shell and browsing | Done, launch animation disconnected |
| 2 | File operations | Built, phone checklist open |
| 3 | Safety | Mostly built |
| 4 | Finding files | Filter disconnected |
| 5 | Quick access | Recent page disconnected |
| 6 | Power browsing | Early |
| 7 | First release | Polish and device testing open |
| 8 | Audio | **In progress** |
| 9 | Video | Basic preview only |
| 10 | Image viewer | **In progress** |
| 11 to 19 | Extras to smart tools | Planned (storage screen started) |

## Foundation

### 1. App shell and browsing
- [x] Kotlin and Compose project
- [x] Light and black themes, bottom bar, side drawer
- [x] Storage access flow and first-run states
- [x] Folder listing, breadcrumbs, natural order, memory cards
- [x] Folder unfold, tab transitions, predictive back
- [x] Reduce motion, open with another app
- [~] Launch animation (disconnected)

### 2. File operations
- [x] New folder and rename
- [x] Delete with held press
- [x] Copy and move with carry stack
- [x] Multi-select and share

### 3. Safety
- [x] Trash, restore and undo
- [x] Transfer progress, pause and cancel
- [x] Name-clash prompts
- [~] Storage full: transfer is refused; space needed and cleanup offer missing
- [ ] Foreground service so long copies survive in the background
- [ ] Tests for Trash, Arrange and BatchRename

### 4. Finding files
- [x] Search by name
- [x] Sort
- [~] Filter (disconnected)
- [x] Grid and list, thumbnails, file types

### 5. Quick access
- [x] Favorites
- [~] Recent: photos and videos show on Home; full page disconnected
- [x] Hidden files toggle
- [x] Details (basic: size, date, path)

### 6. Power browsing
- [ ] Deck sheets for open folders
- [ ] Two panes on wide screens
- [x] USB OTG drives
- [x] Transfer tool: check, duplicates, verify, resume, sync, routines, history, free up (needs phone test)
- [x] Transfer: review and untick files, new counts on routines, retry failed, Pause in the notification (needs phone test)
- [x] Batch rename with preview (base name)

### 7. First release
- [x] Image preview (double-tap zoom)
- [x] Text preview
- [~] Accent colors (disconnected)
- [ ] Image and text preview transitions, performance check
- [ ] Test on several devices and release

## Media

### 8. Audio (in progress)
- [x] Basic playback
- [x] Cover-art player (replaces the morphing shape; needs phone test)
- [x] Queue view
- [x] Sleep timer
- [x] Playback speed, 0.5x to 2x (needs phone test)
- [x] Background playback, notification, lock-screen controls (needs phone test)
- [x] Playlists and history (needs phone test)
- [x] Equalizer and amplification (needs phone test)
- [ ] Gapless playback

### 9. Video
Reuse `ui/actions/MediaGestures.kt`: blue volume bar on the right, yellow brightness bar on the left, double tap for 10 seconds.

- [x] Playback with resume and history (needs phone test)
- [x] Gestures and orientation (needs phone test)
- [x] Subtitles and audio tracks (needs phone test; embedded subtitles limited to what Android reads)
- [x] Display modes and zoom (needs phone test)
- [x] Picture-in-Picture and shrink-to-window transition (needs phone test)

### 10. Image viewer
- [x] Pinch zoom, pan, rotate (needs phone test)
- [x] Fit (needs phone test)
- [x] Editor: crop, turn, mirror, light, looks, resize; saves a copy (needs phone test)
- [x] Slideshow and animated images (needs phone test)
- [ ] Image metadata

## Later milestones

### 11. Everyday extras
- [ ] Home screen shortcuts
- [ ] Widgets
- [ ] Settings and playlist backup

### 12. Documents and archives
- [ ] PDF preview
- [ ] Formatted Markdown, JSON, XML, CSV, HTML (plain text view exists)
- [ ] Browse archives, compress and extract

### 13. Storage care
- [~] Storage screen: free space and size by category
- [ ] Duplicate detection
- [ ] Cleanup assistant
- [ ] Hashing and integrity checks

### 14. Security and apps
- [x] App lock (needs phone test)
- [ ] Hidden vault (button shows "soon")
- [ ] APK and app manager

### 15. Organisation
- [x] Tags (needs phone test)
- [x] Saved searches (needs phone test)

### 16. Network
- [ ] SMB, FTP, SFTP

### 17. Cloud
- [ ] Google Drive, Dropbox, OneDrive

### 18. Smart tools
- [x] Folder rules (1.65.0)
- [ ] Search inside files

### 19. Beyond
- [ ] Device-to-device transfer and sync
- [ ] Desktop application
- [ ] Editors, conversion, downloads, more encryption

The order may change as the project progresses.
