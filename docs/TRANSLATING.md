# Adding a language

1. Copy `app/src/main/res/values/strings.xml` to `values-<lang>[-r<REGION>]/` and translate the values. Keep names and placeholders (`%1$s`, `%d`). Use the plural forms that language needs.
2. Add the tag to `AppLanguage.kt`, and map phone locales to it in `AppLanguage.tag`.
3. Add one line to `languages` in `ui/screens/Language.kt`, a `flag_xx.xml`, and a `language_…` label in every full translation.
4. Add `assets/privacy-<lang>.txt`, a translation of `assets/privacy.txt` with the same headings.
5. Run `python3 tools/check_translations.py`. It must report no problems.

The checker also enforces these:

- Wrap a value in double quotes if it starts or ends with a space or has two in a row, or Android drops them.
- Icons are chosen from the English behind a label. If the checker reports a wrong icon, give the two English words different translations.
- Numbers formatted in Kotlin must pass `Words.locale()`.

Check by hand: a language with its own digits is listed in `AppLanguage.OWN_DIGITS`, and USB drives are recognised in `data/StorageVolumes.kt`.

Right-to-left languages also need a layout check.

# Writing new screens

Never type visible text into Kotlin. Add it to `values/strings.xml` and use `stringResource` or `pluralStringResource`.

Outside composables, use `Words.of(R.string.name, args)`.

# Planned languages

Spanish, Portuguese (Brazil), Indonesian, Swahili, Turkish, Vietnamese, Russian, Italian, German, French and Thai have a tag, flag and name already. To release one, add its `values-*` strings and plurals, move its line from `planned` to `languages` in `ui/screens/Language.kt`, and map it in `AppLanguage.tag`.
