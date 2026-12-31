# Quality

## Automatic (every push)

| Gate | Catches |
|---|---|
| `projectChecks` | Version mismatch, new permissions, Android code in `core`, extra springs, emoji icons, TODO markers, signing keys |
| `:core:test` | Ordering, file kinds, folder reading, folder stack, size formatting |
| `:app:lintDebug` | Android API misuse |
| `:app:assembleDebug` | It compiles and packages |

## Phone checklist for 1.78.10-alpha

- [ ] Progress bar is there after the first song, after fast skipping, from the lock screen and when paused
- [ ] Skip quickly through many songs with covers: the notification ends on the right cover every time
- [ ] A song with no cover: black and white headphones, in Light, Dark and AMOLED Black
- [ ] Lock screen, paused, and after closing the app

## Phone checklist for 1.78.9-alpha

- [ ] It builds, and `:core:test` passes
- [ ] File Galaxy: tap an island, tap again to fly in, open space to go back, the trail, drag to part the dots
- [ ] File Galaxy: internal storage, a card or OTG, an empty folder, a very full folder, leave while measuring
- [ ] Delete one file and a big folder: the hole reaches, swallows and blinks shut
- [ ] Light, dark, AMOLED Black, landscape, large text, Reduce motion

## Phone checklist for 1.78.7-alpha

- [x] It builds, debug and release
- [x] Hold the app icon: Liked shows a heart and opens Liked (remove and re-add if it was pinned)
- [x] Open the video editor, text editor, documents and audio studio once

## Phone checklist for 1.78.6-alpha

- [x] Delete one file, then a big folder: the hole opens low or in the middle as the burst did, takes the files and closes
- [x] Cancel a slow delete: no animation
- [x] Light, dark and AMOLED Black: rim and files are clear
- [x] Landscape; Reduce motion on: no animation; taps still work while it plays

## Phone checklist for 1.78.5-alpha

- [x] Audio list: play, skip many songs in the full player, close: the playing song is in view
- [x] The same in a Browse folder, a playlist, and tile view; with shuffle on
- [x] Scroll a list away with only the small card showing: it is not pulled back
- [x] Video editor: no words under skip-to-end; it still jumps to the end
- [x] Auto backup Daily: set the phone date one day ahead, reopen: a new backup date
- [x] Settings: front rows show only icon and name; search still opens each setting
- [x] App page for AveFiles: no "View network connections"; then play and export in the video editor and play a video
- [x] Orbit: internal storage, a card or OTG; fly in and out, tap a file, drag to spin, Open in Browse
- [x] Orbit: reduced motion, light and dark, large text, a very full folder, leave while measuring

## Phone checklist for 1.78.4-alpha

- [x] Back up, make a playlist, like a file, add a tag, back up again: both dates show
- [x] Restore: playlists, liked files and tags come back; nothing extra is lost
- [x] Switch parts off: they are neither saved nor restored
- [x] Restore the backup before
- [x] Weekly: set the phone date 8 days ahead, reopen: a new backup appears
- [x] Reinstall, allow file access, restore
- [x] An old .avf from 1.78.3 still restores

## Phone checklist for 1.78.3-alpha

- [x] Music list, play, open the full player, one Back: only the player closes
- [x] Same from a list over Browse, Storage and Tools, and again after visiting Apps
- [x] Full player over a subfolder, Back: the folder does not change
- [x] Delete from the player, Back: only the question closes
- [x] Search in a folder, a list and Tools; Back closes the search first
- [x] Find and replace in a text file, and the play queue: Back closes only that
- [x] From each search (Find, folder, Apps, Tools, Settings) open a result: keyboard gone

## Phone checklist for 1.78.2-alpha

- [x] Tools > App details opens Apps; tap an app; Back twice returns to Tools
- [x] APK file > App details: compare section, for an installed, older, newer and missing app
- [x] APK file and saved .apks: Install works, cancel is quiet, "unknown apps" permission is asked
- [x] Save icon: check its pixel size on a few apps; app list opens without new delay
- [x] Both search bars have no paste icon
- [x] Remove details on a camera photo with location; the copy shows none
- [x] Delete lyrics: window appears; Cancel keeps them

## Phone checklist for 1.78.1-alpha

- [x] Home with OTG, card, both: the gap above the drive tile equals the gap between tiles; the drive has not moved
- [x] Home without a drive looks as before
- [x] App page, an app with verified links (YouTube, Claude): the count matches Android's Open by default page
- [x] If it says Android does not tell: note the phone model and Android version
- [x] Turn link opening off in Android: the note appears on return
- [x] An app with no links; a browser; Link settings opens the right page

## Phone checklist for 1.78.0-alpha

- [x] Apps: tap an app, the page slides in; Back returns to the same place in the list
- [x] Each circle: Open, Save APK, Share, Save icon, App settings (gear), Uninstall (the page closes)
- [x] A system app: Uninstall is greyed; an app with no screen: Open is greyed
- [x] A split app (Play Store install): the .apks holds every part; bundle off saves the base APK only
- [x] Choose a save folder on the phone and on a card; remove the card: a clear message, no half file
- [x] Usage access off and on: the size bar appears on return
- [x] Copy the SHA-256, then Check against copied: matches; another app's: does not
- [x] Inside the APK: folders, search, base and split parts, save and share one file
- [x] A very large app: the page opens without freezing; Screens list scrolls smoothly
- [x] Select several apps: Save and Share
- [x] Home with OTG, card, both and none: tiles the same size, drive tile not cut, also large text
- [x] Light, black, one other language

## Phone checklist for 1.77.6-alpha

- [x] Player: swipe the song name left and right; the song changes.
- [x] Playlists: New playlist opens a window; Create adds it; a taken name is refused.
- [x] OTG and card tiles: one line for space, bar at the foot, also in Russian and with large text.
- [x] Tap sync: finish all lines, then stop early, then let the song end; the taps stay and save beside the song.
- [x] Reset: change AMOLED Black, text size and Trash, hold, and see them return with a message.
- [x] Use device theme is on for a fresh install; choosing Light or Dark turns it off.
- [x] Photo and audio studios show the Import pill, then their circles.

## Phone checklist for 1.77.4-alpha

- [x] Lyrics: top and bottom lines fade fully, long lines, both scroll directions, reduced motion, smallest and largest size
- [x] Lyrics in Hindi, Bengali and Chinese show correctly
- [x] Photo and audio studio circles: each opens its action; large text, every language
- [x] Licences list shows Inter Display

## Phone checklist for 1.77.3-alpha

- [x] Scroll and swipe the lyrics window to both ends: no shaking; small screen and large text
- [x] All lines: tap plays from there; paste; replace and delete ask first

## Phone checklist for 1.77.2-alpha

- [x] Timing, speed, line buttons and reset, timed and plain lyrics; kept after restart
- [x] Size slider; tap, undo, leave early (nothing lost)
- [x] Save, change timing, update, remove; a file made by someone else is never replaced

## Phone checklist for 1.77.1-alpha

- [x] Long lines wrap; scrolling is smooth both directions; reduced motion
- [x] Panel: small screen, large text, plain-text lyrics, no lyrics
- [x] Playlist and lyrics icons

## Phone checklist for 1.77.0-alpha

- [x] Add LRC, SRT, VTT, TTML and text files; a wrong file shows a message
- [x] Overlay follows seeking; gestures on the cover still work
- [x] Pause, earlier, later, tap to sync, save, delete; kept after restart
- [x] Both settings, every language

## Phone checklist for 1.75.25-alpha

- [x] Replace, Restore, Discard, Keep editing, Close pop-ups show icons
- [x] Queue opens at the playing song, first and last song too; follows the next song
- [x] Save a 12 MP and a 50 MP photo: note the size of the copy, no crash
- [x] Save 1080p and 4K videos at the defaults: resolution, sound, phone without 4K encoding
- [x] Reverse, freeze and photo clips from 4K: time taken, no crash
- [x] Save audio as M4A and MP3 at 320 kbps, mono and stereo
- [x] Long PDF and large comic: sharp at zoom, no crash in scroll and swipe

## Phone checklist for 1.75.24-alpha

- [x] Run the 1.75.23 list and the 1.76 lists below
- [x] Update over 1.76.6 and over 1.75.23: installs, settings and video drafts stay
- [x] Block screenshots on: the video editor is blocked too, also after unlock
- [x] Text size Large: the video editor still fits
- [x] PDF, comic, plain text, vault PDF and text: pinch, double-tap, drag sideways, fling while zoomed, reach the first and last page edges
- [x] Swipe pages: zoom, drag to the edge, swipe on; the next page is unzoomed
- [x] A tap still hides and shows the bar; the scroll handle still drags
- [x] Word, sheet, slide and Markdown: pinch, then drag sideways in Swipe pages

## Phone checklist for 1.75.23-alpha

- [x] App lock at once: start a long export, press Home, unlock: it is still running
- [x] App lock: Photo on top from the system picker, unlock: the photo is there
- [x] Keyframe a text, move it, delete it: it goes
- [x] Fill canvas, slide a landscape video in 9:16, save: the file matches the preview, no black edge
- [x] Same with keyframes, and with a rotated and mirrored clip
- [x] Reverse a clip with keyframes, trim it, turn reverse off
- [x] Freeze in the middle, at the start and near the end; one Undo removes it
- [x] Pull a looping short song shorter, move it, save
- [x] Choose a clip, then tap the transition mark beside it
- [x] Silent video: no Detach sound; a video with 5.1 sound exports
- [x] Two video layers both move while playing
- [x] Close right after a change, open again: the change is in the draft
- [x] Release build: the items above once more

## Phone checklist for 1.76.6-alpha

- [x] Scroll Settings down, open a page, go back (arrow and gesture): same place
- [x] Backup & Recovery: no backup, back up, replace prompt, restore; the .avf is in Download
- [x] With only the old AveFiles-settings.txt: it restores
- [x] Reset from Your settings

## Phone checklist for 1.76.5-alpha

- [x] Snapshot, replace prompt, Rewind with and without a snapshot, Fresh start
- [x] Delete one small file: burst low, as before. Delete a big folder: ring fills, then burst from the middle
- [x] Cancel a slow delete: no burst
- [x] Copy a location, paste into both searches: folder, file, deleted path

## Phone checklist for 1.76.4-alpha

- [x] Debug and release APKs build and open; then run the 1.76.3-alpha list

## Phone checklist for 1.76.3-alpha

- [x] Someone already on Black stays on AMOLED Black after the update
- [x] Drawer: only Light and Dark, same animation; Dark is black while AMOLED Black is on
- [x] Match the phone: switch the phone's theme; tapping the drawer turns it off
- [x] Text size: Small and Large on every tab, docked windows and Settings
- [x] Save settings, change some, restore; also with no saved file
- [x] Use Trash off and on: delete wording follows
- [x] Settings order, search (including "restore") and every language

## Phone checklist for 1.76.2-alpha

- [x] Release APK builds, installs and opens; About shows 1.76.2-alpha
- [x] Saved previews: the size limit still applies after browsing many pictures

## Phone checklist for 1.76.1-alpha

- [x] Settings: each row opens a page or a docked window; Back closes one step at a time
- [x] Search: find by part of a word; each result opens the right place
- [x] Each accent colour in light, dark and black; Default looks as before
- [x] Row size and grid columns: preview matches Browse
- [x] Message time; video controls time; hold time, in the try button and a real delete
- [x] History off: nothing new is listed for songs or videos
- [x] Saved previews: limit and Clear; Reset settings needs a held press
- [x] Docked windows with large text: everything can be reached by scrolling
- [x] Storage: no arrows; "System and other" shows the message

## Phone checklist for 1.76.0-alpha

- [x] Drawer: Settings opens its page; Back returns to the drawer
- [x] Language still changes and Settings stays open; Reduce motion, Haptics, hidden files and Reset vault work
- [x] Open the app on Browse, then Tools: close it fully and open again; also without file access
- [x] Back twice on Home: one Back only warns; Back still closes the drawer, search and pages first
- [x] Reopen last folder: restart, then Back goes up one folder at a time; also after removing that drive or folder
- [x] File endings, previews and dates in Browse, list and grid
- [x] Videos: resume off and on, each double-tap jump (music too), each hold speed, swipes off
- [x] Block screenshots: app, Settings, both video windows; still on after leaving the vault; off again when switched off
- [x] Saved previews: the size shows, Clear empties it and pictures come back
- [x] Reset settings needs two taps; language and theme stay
- [x] Settings in every language, large text, light, dark and black
- [x] App lock: leave with Settings open and come back; the lock must be on top

## Phone checklist for 1.75.22-alpha

- [x] New folder: confirm with keyboard Done, then with the tick: no crash
- [x] New folder and rename: leave by Cancel, Back, opening another folder, another tab
- [x] Rename, then change the filter or search while the name is open
- [x] Delete and move small folders several times in a row, with Trash on and off
- [x] While moving: New folder, then Drop inside it

## Phone checklist for 1.75.16-alpha

- [x] Changelog: open notes fill the width; the day never covers them
- [x] Changelog search: try "vualt", "1.73", "28 dec"; Back closes the search and returns to the same place

## Phone checklist for 1.75.15-alpha

- [x] Changelog: the day stays in the margin while scrolling and the next day pushes it away
- [x] Changelog: scroll handle appears and drags; tap opens and closes a release; light, dark and black
- [x] README no longer has Install, Build or Project layout; they are in docs

## Phone checklist for 1.75.14-alpha

- [x] About: tap the version line: the changelog opens, newest open, the rest closed; the day bars jump
- [x] Tags: pick a colour by its tag; search filters show tag badges
- [x] Tags: Delete tag and Delete search look like Edit and ask first
- [x] Apps: tap opens Android app settings; three dots open the menu
- [x] Previews and app icons are sharp; a long gallery scroll stays smooth and does not close the app

## Phone checklist for 1.75.13-alpha

- [x] Pause a song, then a video, and delete it: the next one stays paused
- [x] Open a long song in the editor and tap Cut silence at once: the end is not cut off
- [x] Photo editor: save a see-through PNG as JPG: white, not black
- [x] With app lock on, open a file from another app: it opens after unlocking
- [x] Transfer finishes and notification clears; a second transfer starts
- [x] Make a ZIP, with and without a password

## Phone checklist for 1.75.12-alpha

- [x] Video editor: save, add a clip, add a picture, freeze and reverse still work
- [x] Audio editor: save M4A and WAV; save to a card and pull it: a message, no crash
- [x] Trim both ends of a clip and a title; also in a video under one second
- [x] Images to PDF with the name cleared: the file is visible

## Phone checklist for 1.75.11-alpha

- [x] Apps: Save APK twice gives two files; share two apps at once and both arrive
- [x] Music: tap another song, then Next at once: it starts from the beginning
- [x] Video with a small .srt or .sub beside it still shows subtitles

## Phone checklist for 1.75.10-alpha

- [x] Show hidden files, open a hidden folder and search: results appear
- [x] Save a copy of a text file with no extension: no dot at the end of the name
- [x] Video: drag the seek bar, close the player, open another video and drag again

## Phone checklist for 1.75.9-alpha

- [x] Home: Audio shows headphones, Downloads shows arrow-down-to-line
- [x] Unpack a ZIP holding A.txt and a.txt: both files appear
- [x] Remove picture details from a normal WebP still works

## Phone checklist for 1.75.8-alpha

- [x] Home: Videos and Apps show the new icons in light, dark and black; USB drive icon on Home and Transfer
- [x] Open source licenses no longer lists the Android robot
- [x] Video and audio: percentage inside the pill at 0%, 100% and 200%; readable as yellow reaches the top; large system text
- [x] About: Permissions pill opens the page; Back returns to About; each Revoke or Allow opens Android and updates on return
- [x] Permissions page in one other language

## Phone checklist for 1.75.7-alpha

- [x] Home: Videos and Others icons match the rest in light, dark and black
- [x] About has no icon credit; Open source licenses still lists the Android robot

## Phone checklist for 1.75.6-alpha

- [x] Trash from the drawer opens at once, first time and again; closing while it loads keeps it closed
- [x] Home: the Apps icon matches the others in light, dark and black

## Phone checklist for 1.75.5-alpha

- [x] Full player: controls higher, cover larger and square, also while the queue opens and closes
- [x] Liked: unlike from the row menu, a selection and the player; the file leaves at once with a heart message
- [x] Playlists: the create button shows only the icon and still creates

## Phone checklist for 1.75.4-alpha

- [x] Home dial shows USED with Free first among the changing figures; Storage leads with free space
- [x] Haptics switch still remembered after restart

## Phone checklist for 1.75.3-alpha

- [x] Long-press in Audio, Videos, Downloads, search, Browse (list and grid), Apps, Trash, Vault: nothing moves
- [x] Haptics off: no buzz on long-press, drag, swipe clean-up or in dialogs; still off after restart
- [x] Cache: thumbnails still appear after restarting; Android storage settings show the cache staying near 200 MB or less

## Phone checklist for 1.75.2-alpha

- [x] Delete sheets: Cancel and Delete match; no black hole, also when emptying Trash
- [x] Messages show fitting icons; notifications show one progress bar
- [x] Home with and without a drive, also with large text
- [x] Storage headline; level pill; double tap in both players
- [x] Organise Downloads, Folder rules, Folder sizes, Hidden files, Remove details, in black and light
- [x] Bottom of Tags, Transfer, Swipe clean-up, Folder rules: with music card, bubble and nothing playing

## Phone checklist for 1.75.1-alpha

- [x] Tags, Trash, Transfer (with and without a drive), Make ZIP, password and opening a ZIP, in black and light
- [x] Delete: one tap on the red button; black hole; copy and move panel
- [x] Empty trash whirlpool
- [x] Notifications for copy, move, delete, ZIP, extract, export and transfer, collapsed and expanded
- [x] Tap songs many times, also after watching a video; open from the media card
- [x] Collapse and expand the music card after dragging it up
- [x] Swipe clean-up: speed, preview size, bottom button
- [x] Selected apps show a total with Usage access

## Phone checklist for 1.75.0-alpha

- [x] `assembleRelease` finishes and `apksigner verify` accepts the APK
- [x] The release APK installs beside the debug one
- [x] Release build only (it is shrunk): PDF viewer and tools, video editor export, MP3 export, editor drafts reopen, drives on Home

## Phone checklist for 1.74.0-beta

- [x] Hold to delete is white and fills red in Black and Light; letting go early does nothing
- [x] Trash, Storage, playlist and history delete buttons are red
- [x] Free space now, folder rule, tag and saved search delete with one held press
- [x] About lists Notifications and System settings, and each opens its Android page
- [x] Scroll handle, volume and light drags

## Phone checklist for 1.73.6-beta

- [x] Connect and remove a drive: the bottom bar keeps its size and nothing jumps
- [x] Large text and a small screen: Home scrolls above the bar

## Phone checklist for 1.73.5-beta

- [x] One drive, then a drive and a card: tiles sit two to a row, nothing cut off, also in Russian and with large text
- [x] Tap opens the drive; the connected and removed messages show under the tiles

## Phone checklist for 1.73.4-beta

- [x] Large copy, move, ZIP and extract with the app left: progress, then a finished notification
- [x] Cancel from the notification for each
- [x] Export a long video and audio file, leave the app, check progress, Cancel and the result (Android 15 and older)
- [x] A small copy shows no notification
- [x] Refuse notifications: the job still finishes

## Phone checklist for 1.73.3-beta

- [x] Find: "videos", "100mb", "today", "photos yesterday", also in the app's language
- [x] A file named after a keyword is still found
- [x] Folder header shows the size of its files

## Phone checklist for 1.73.2-beta

- [x] Leave the app during a copy: a finished notification arrives; none after Cancel
- [x] Pause shows on screen and in the notification; screen stays on only while copying
- [x] Used-space bars under From and To
- [x] Percentages in Turkish and Bengali

## Phone checklist for 1.73.1-beta

- [x] Untick files in Review, for copy and for two-way sync; space and counts follow
- [x] Routine shows the new count, then 0 after running it
- [x] Retry one failed file and Retry failed
- [x] Pause and Continue from the notification and from the screen
- [x] Screen off for a long copy
- [x] Three dots on a drive, at its root and in a subfolder; Back returns to the folder
- [x] Suggestions, Fit what I can on a nearly full drive, choices remembered

## Phone checklist for 1.73.0-beta (use copies of files first)

- [x] OTG and memory card: From, To and Swap; FAT32 drive with a file over 4 GB
- [x] Copy twice: the second check skips everything
- [x] Unplug during a copy, reconnect, run again: it continues
- [x] Move: originals go only after the copy is there; tags follow
- [x] Two-way sync twice: nothing new the second time
- [x] Screen off during a long copy; notification Cancel; refuse the notification permission
- [x] Routine, history, free up phone; black and light themes, one other language

## Phone checklist for 1.72.1-beta

- [x] Swipe then press Back at once; open another folder: count starts from 1
- [x] Skip, delete that file from the viewer, Undo
- [x] Sort the top level of storage: title says Internal storage
- [x] Export each editor with no edits, in another format

## Phone checklist for 1.72.0-beta

- [x] Video: left drag shows yellow light, right drag blue volume, same spot; switch quickly between them
- [x] Volume turns green above 100% and back; controls hide while dragging and return
- [x] Audio: both sides change volume; light theme and pale artwork
- [x] Export in photo, audio and video editors, enabled and greyed; Cancel during audio export

## Phone checklist for 1.71.1-beta

- [x] Video editor play and pause are clear; long file name on a delete sheet

## Phone checklist for 1.71.0-beta

- [x] Delete sheet in black and light themes: empty folder, full folder, new file
- [x] Hold to delete fills and stays readable; Trash page delete buttons
- [x] Open shows the new icon in category menus

## Phone checklist for 1.70.1-beta

- [x] Tap a photo, video, PDF and song: opens in AveFiles, Back returns to the same card
- [x] Delete a file from the viewer: the next card appears
- [x] Free space now shows Freed; Trash shows no old message

## Phone checklist for 1.70.0-beta

- [x] Swipe up skips; the file returns at the end; Undo brings it from above
- [x] Kept files are not asked again; Show kept files again works
- [x] Three sort orders; Back returns to the same folder
- [x] Reduce motion fades; TalkBack offers Trash, Keep and Skip

## Phone checklist for 1.69.0-beta

- [x] Swipe left, right and fling; a short drag springs back; back gesture still works
- [x] Undo after keep and after trash, also from the end screen
- [x] Trashed files appear in Trash; Free space now needs two taps
- [x] Photo, video, PDF, very long name; rotate and switch tabs mid-sort
- [x] Memory card folder, largest font, one other language

## Phone checklist for 1.68.0-beta

- [x] Tag two files and a folder; dots show in the list and grid
- [x] A part-ticked box fills on the first tap and clears on the second
- [x] Rename and move a tagged folder; files inside keep their tags
- [x] Delete, then Undo; also restore from Trash later: tags return
- [x] Hide and unhide keeps tags
- [x] Run a folder rule and its undo; tags follow
- [x] Tags page: open, edit, delete (two taps); Back returns step by step
- [x] Save a search from Search and from a folder; run both, close the app, run again
- [x] Tag from the picture viewer, document viewer, video player and audio player
- [x] Black, dark and light themes, largest font, and one other language

## Phone checklist for 1.65.1-beta

- [x] A PDF rule moves a file; undo puts it back
- [x] A moved picture shows in the gallery
- [x] Check on open lists files and moves nothing until the tick
- [x] Back works from editor, folder list and preview

## Phone checklist for 1.32-beta (vault; use copies of files first)

- [x] The old password still opens the vault
- [x] Move in from Browse, Audio, the picture viewer and the video player
- [x] Open a picture, video, song and PDF inside the vault
- [x] Move out returns the file to its folder
- [x] Move in a large video, press Home, return; nothing is lost
- [x] Five wrong passwords make you wait
- [x] Screenshot fails inside the unlocked vault and works again after leaving it
- [x] Drag a message a little and let go; it returns

## Phone checklist for 1.19-beta

- [x] MP4 and MKV play; an unsupported file shows a message
- [x] Left swipe changes brightness (yellow), right swipe volume (blue), sideways seeks
- [x] Double tap sides jumps 10 s; middle zooms; hold plays at 2x
- [x] Reopen a half-watched video; it resumes
- [x] Matching .srt loads; delay and size work
- [x] Each display mode, pinch, rotate, lock
- [x] Shrink, drag, resize, expand, close the floating window
- [x] Press Home while playing; Picture-in-Picture opens and its buttons work
- [x] Rotate the phone elsewhere in the app; nothing is lost

## Phone checklist for 1.18-beta

- [x] Player and floating card look right in Light, Dark and Black
- [x] Close and reopen the floating card; nothing is clipped
- [x] Drag the bubble around; a tap still opens the card
- [x] Create, rename, reorder and delete a playlist; restart and check it stays
- [x] History lists played songs
- [x] Equalizer, preset, bass and extra volume change the sound
- [x] Change speed while playing and while paused
- [x] Restart the app; recent pictures appear at once
- [x] Notification cover matches the theme

## Phone checklist for 0.2-beta

- [x] All titles, names and icons are readable in black and light themes
- [x] Long-press lifts a row; tapping others adds them
- [x] Copy, then drag the stack onto a folder; the folder is outlined
- [x] Move, open another folder, press Drop here
- [x] Copy into the same folder keeps both
- [x] Rename selects the name without the extension; a taken name is refused
- [x] New folder appears where you typed it
- [x] Releasing the delete button early deletes nothing
- [x] Cancel a large copy; no partial file remains
- [x] Share one file, then several

## Phone checklist for 0.1-beta

- [x] First launch explains why access is needed
- [x] Refusing shows the "still off" screen; **Try again** works
- [x] Granting access plays the Deck animation and lists storage
- [x] Folders unfold from the tapped row and fold back into it
- [x] Back gesture: drag halfway and return; the folder stays
- [x] Drawer: open with the menu button, drag it shut; back closes it first
- [x] Bar shrinks while scrolling and returns when scrolling up
- [x] Empty folder and `Android/data` show a clear message
- [x] A photo opens in another app
- [x] Light, black and system themes; status bar icons stay readable
- [x] Reduce motion replaces movement with fades
- [x] Rotate the phone inside a folder; you stay there
- [x] Largest font size: rows are still readable
- [x] TalkBack reads the menu button, tabs and rows

## Translation rule (applies to every change)

Any new or changed UI, tool, message or feature must add its text to `values/strings.xml` and to **every** full translation in the same change. Never type visible text into Kotlin. Run `python3 tools/check_translations.py` before finishing. See `docs/TRANSLATING.md`.
