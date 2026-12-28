# Quality

## Automatic (every push)

| Gate | Catches |
|---|---|
| `projectChecks` | Version mismatch, new permissions, Android code in `core`, extra springs, emoji icons, TODO markers, signing keys |
| `:core:test` | Ordering, file kinds, folder reading, folder stack, size formatting |
| `:app:lintDebug` | Android API misuse |
| `:app:assembleDebug` | It compiles and packages |

## Phone checklist for 1.73.6

- [ ] Connect and remove a drive: the bottom bar keeps its size and nothing jumps
- [ ] Large text and a small screen: Home scrolls above the bar

## Phone checklist for 1.73.5

- [ ] One drive, then a drive and a card: tiles sit two to a row, nothing cut off, also in Russian and with large text
- [ ] Tap opens the drive; the connected and removed messages show under the tiles

## Phone checklist for 1.73.4

- [ ] Large copy, move, ZIP and extract with the app left: progress, then a finished notification
- [ ] Cancel from the notification for each
- [ ] Export a long video and audio file, leave the app, check progress, Cancel and the result (Android 15 and older)
- [ ] A small copy shows no notification
- [ ] Refuse notifications: the job still finishes

## Phone checklist for 1.73.3

- [ ] Find: "videos", "100mb", "today", "photos yesterday", also in the app's language
- [ ] A file named after a keyword is still found
- [ ] Folder header shows the size of its files

## Phone checklist for 1.73.2

- [ ] Leave the app during a copy: a finished notification arrives; none after Cancel
- [ ] Pause shows on screen and in the notification; screen stays on only while copying
- [ ] Used-space bars under From and To
- [ ] Percentages in Turkish and Bengali

## Phone checklist for 1.73.1

- [ ] Untick files in Review, for copy and for two-way sync; space and counts follow
- [ ] Routine shows the new count, then 0 after running it
- [ ] Retry one failed file and Retry failed
- [ ] Pause and Continue from the notification and from the screen
- [ ] Screen off for a long copy
- [ ] Three dots on a drive, at its root and in a subfolder; Back returns to the folder
- [ ] Suggestions, Fit what I can on a nearly full drive, choices remembered

## Phone checklist for 1.73.0 (use copies of files first)

- [ ] OTG and memory card: From, To and Swap; FAT32 drive with a file over 4 GB
- [ ] Copy twice: the second check skips everything
- [ ] Unplug during a copy, reconnect, run again: it continues
- [ ] Move: originals go only after the copy is there; tags follow
- [ ] Two-way sync twice: nothing new the second time
- [ ] Screen off during a long copy; notification Cancel; refuse the notification permission
- [ ] Routine, history, free up phone; black and light themes, one other language

## Phone checklist for 1.72.1

- [ ] Swipe then press Back at once; open another folder: count starts from 1
- [ ] Skip, delete that file from the viewer, Undo
- [ ] Sort the top level of storage: title says Internal storage
- [ ] Export each editor with no edits, in another format

## Phone checklist for 1.72.0

- [ ] Video: left drag shows yellow light, right drag blue volume, same spot; switch quickly between them
- [ ] Volume turns green above 100% and back; controls hide while dragging and return
- [ ] Audio: both sides change volume; light theme and pale artwork
- [ ] Export in photo, audio and video editors, enabled and greyed; Cancel during audio export

## Phone checklist for 1.71.1

- [ ] Video editor play and pause are clear; long file name on a delete sheet

## Phone checklist for 1.71.0

- [ ] Delete sheet in black and light themes: empty folder, full folder, new file
- [ ] Hold to delete fills and stays readable; Trash page delete buttons
- [ ] Open shows the new icon in category menus

## Phone checklist for 1.70.1

- [ ] Tap a photo, video, PDF and song: opens in AveFiles, Back returns to the same card
- [ ] Delete a file from the viewer: the next card appears
- [ ] Free space now shows Freed; Trash shows no old message

## Phone checklist for 1.70.0

- [ ] Swipe up skips; the file returns at the end; Undo brings it from above
- [ ] Kept files are not asked again; Show kept files again works
- [ ] Three sort orders; Back returns to the same folder
- [ ] Reduce motion fades; TalkBack offers Trash, Keep and Skip

## Phone checklist for 1.69.0

- [ ] Swipe left, right and fling; a short drag springs back; back gesture still works
- [ ] Undo after keep and after trash, also from the end screen
- [ ] Trashed files appear in Trash; Free space now needs two taps
- [ ] Photo, video, PDF, very long name; rotate and switch tabs mid-sort
- [ ] Memory card folder, largest font, one other language

## Phone checklist for 1.68.0

- [ ] Tag two files and a folder; dots show in the list and grid
- [ ] A part-ticked box fills on the first tap and clears on the second
- [ ] Rename and move a tagged folder; files inside keep their tags
- [ ] Delete, then Undo; also restore from Trash later: tags return
- [ ] Hide and unhide keeps tags
- [ ] Run a folder rule and its undo; tags follow
- [ ] Tags page: open, edit, delete (two taps); Back returns step by step
- [ ] Save a search from Search and from a folder; run both, close the app, run again
- [ ] Tag from the picture viewer, document viewer, video player and audio player
- [ ] Black, dark and light themes, largest font, and one other language

## Phone checklist for 1.65.1

- [ ] A PDF rule moves a file; undo puts it back
- [ ] A moved picture shows in the gallery
- [ ] Check on open lists files and moves nothing until the tick
- [ ] Back works from editor, folder list and preview

## Phone checklist for 1.32 (vault; use copies of files first)

- [ ] The old password still opens the vault
- [ ] Move in from Browse, Audio, the picture viewer and the video player
- [ ] Open a picture, video, song and PDF inside the vault
- [ ] Move out returns the file to its folder
- [ ] Move in a large video, press Home, return; nothing is lost
- [ ] Five wrong passwords make you wait
- [ ] Screenshot fails inside the unlocked vault and works again after leaving it
- [ ] Drag a message a little and let go; it returns

## Phone checklist for 1.19

- [ ] MP4 and MKV play; an unsupported file shows a message
- [ ] Left swipe changes brightness (yellow), right swipe volume (blue), sideways seeks
- [ ] Double tap sides jumps 10 s; middle zooms; hold plays at 2x
- [ ] Reopen a half-watched video; it resumes
- [ ] Matching .srt loads; delay and size work
- [ ] Each display mode, pinch, rotate, lock
- [ ] Shrink, drag, resize, expand, close the floating window
- [ ] Press Home while playing; Picture-in-Picture opens and its buttons work
- [ ] Rotate the phone elsewhere in the app; nothing is lost

## Phone checklist for 1.18

- [ ] Player and floating card look right in Light, Dark and Black
- [ ] Close and reopen the floating card; nothing is clipped
- [ ] Drag the bubble around; a tap still opens the card
- [ ] Create, rename, reorder and delete a playlist; restart and check it stays
- [ ] History lists played songs
- [ ] Equalizer, preset, bass and extra volume change the sound
- [ ] Change speed while playing and while paused
- [ ] Restart the app; recent pictures appear at once
- [ ] Notification cover matches the theme

## Phone checklist for 0.2

- [ ] All titles, names and icons are readable in black and light themes
- [ ] Long-press lifts a row; tapping others adds them
- [ ] Copy, then drag the stack onto a folder; the folder is outlined
- [ ] Move, open another folder, press Drop here
- [ ] Copy into the same folder keeps both
- [ ] Rename selects the name without the extension; a taken name is refused
- [ ] New folder appears where you typed it
- [ ] Releasing the delete button early deletes nothing
- [ ] Cancel a large copy; no partial file remains
- [ ] Share one file, then several

## Phone checklist for 0.1

- [ ] First launch explains why access is needed
- [ ] Refusing shows the "still off" screen; **Try again** works
- [ ] Granting access plays the Deck animation and lists storage
- [ ] Folders unfold from the tapped row and fold back into it
- [ ] Back gesture: drag halfway and return; the folder stays
- [ ] Drawer: open with the menu button, drag it shut; back closes it first
- [ ] Bar shrinks while scrolling and returns when scrolling up
- [ ] Empty folder and `Android/data` show a clear message
- [ ] A photo opens in another app
- [ ] Light, black and system themes; status bar icons stay readable
- [ ] Reduce motion replaces movement with fades
- [ ] Rotate the phone inside a folder; you stay there
- [ ] Largest font size: rows are still readable
- [ ] TalkBack reads the menu button, tabs and rows

## Translation rule (applies to every change)

Any new or changed UI, tool, message or feature must add its text to `values/strings.xml` and to **every** full translation in the same change. Never type visible text into Kotlin. Run `python3 tools/check_translations.py` before finishing. See `docs/TRANSLATING.md`.
