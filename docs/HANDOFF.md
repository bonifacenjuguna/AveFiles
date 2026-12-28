# Hand-off rules

One roadmap version at a time. Each must work on its own.

Every delivery includes:

1. Full project zip (and a patch zip from 0.2-beta on).
2. Commit subject, commit description and tag, each in its own separate text block, plain text only, never as git or PowerShell commands.
3. ROADMAP.md ticked, CHANGELOG.md updated, version raised (ending in -beta unless the owner names another suffix) in `app/build.gradle.kts` (`versionName` and `versionCode`).
4. docs/NEW_CHAT_PROMPT.txt rewritten for the next step.
5. An honest note of what was tested and what was not.

## Design rules (always)

- No cards (Home's existing cards are the only exception), no gradients, no emoji as icons.
- Change only the pages that were asked for.
- The full list is in docs/PRODUCT.md, "Design rules".

## Credits (always)

Anything from outside that ships in the app (library, including what a library brings with it, font, icon, sound, image, data or copied code) is credited in the same change:

1. A line in `ui/screens/Licenses.kt`, in its category, or a new category if none fits.
2. Its licence text in `app/src/main/assets/licenses/`.
3. A note in `docs/THIRD_PARTY.md`.

## Translation rule (applies to every change)

Any new or changed UI, tool, message or feature must add its text to `values/strings.xml` and to **every** full translation in the same change. Never type visible text into Kotlin. Run `python3 tools/check_translations.py` before finishing. See `docs/TRANSLATING.md`.
