# Adding a language

1. Copy `app/src/main/res/values/strings.xml` to `values-<lang>[-r<REGION>]/` and translate the values. Keep names and placeholders (`%1$s`, `%d`). Use the plural forms that language needs.
2. Add the tag to `AppLanguage.kt`, and map phone locales to it in `AppLanguage.tag`.
3. Add one line to `languages` in `ui/screens/Language.kt`, a `flag_xx.xml`, and a `language_…` label in every full translation.
4. Run `python3 tools/check_translations.py`. It must report no problems.

Right-to-left languages also need a layout check.

# Writing new screens

Never type visible text into Kotlin. Add it to `values/strings.xml` and use `stringResource` or `pluralStringResource`.

Outside composables, use `Words.of(R.string.name, args)`.

# Planned languages

Spanish, Portuguese (Brazil), Indonesian, Bengali, Swahili, Turkish, Vietnamese, Russian, Italian, German, French and Thai have a tag, flag and name already. To release one, add its `values-*` strings and plurals, move its line from `planned` to `languages` in `ui/screens/Language.kt`, and map it in `AppLanguage.tag`.
