# Adding a language

1. Copy `app/src/main/res/values/strings.xml` to `values-<lang>[-r<REGION>]/` and translate the values. Indonesian, Hebrew and Yiddish folders use the old codes `values-in`, `values-iw` and `values-ji`. Keep names and placeholders (`%1$s`, `%d`). Use the plural forms that language needs.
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

# Mistakes made in earlier languages

Check each of these before releasing a new one.

| What went wrong | What to do | Checked by script |
|---|---|---|
| Spaces vanished and words ran together | Quote values with edge or double spaces | Yes |
| Two labels shared one word and got the wrong icon | Give them different words | Yes |
| English stayed inside a translation file | Translate it, or list a real brand name in `SAME_AS_ENGLISH` | Yes (whole values only) |
| A plural form was missing | Add the language to `FORMS` with every form it needs | Yes |
| English was added to saved file names, like "(edited)" | Use the `name_…` strings | Yes (this pattern) |
| The default PDF name and the sorting of the language list stayed English | Use `Words.of` and `Words.locale()`, never `Locale.UK` | No |
| Errors from the core module showed in English | Add them to `CoreWords.kt` | Yes (literal `IOException` and `fail` messages) |
| Dates and "time ago" followed the phone, not the app | Use `Words.date` and `Words.ago` | No |
| Numbers ignored the app language | Format with `Words.locale()` | Yes |
| Widget and notification kept the old language | Test both after switching | No |
| USB drives showed as memory cards | Check `data/StorageVolumes.kt` on a phone in that language | No |
| Letter spacing broke Hindi and Bengali script | Check the Home "used" label and other spaced labels | No |
| Long words were cut off under icons | Check narrow buttons on a phone | No |
| Privacy and licences pages stayed English | Add `privacy-<lang>.txt` and the `lic_…` strings | Privacy: yes |
| Sentences built from pieces broke grammar, like "3 items moved" | Read the Kotlin that joins them, and word the pieces so they fit any number and gender | No |
| A count of one met a plural word, like "1 arquivo excluídos" | Where a value is dropped into a sentence, use "Label: value" or a plural resource | No |
| One word served two labels of different gender or meaning | Search `R.string.<name>` to see every place before translating a short word | No |
| Rare file names stayed English: PDF (locked) and (unlocked) copies, saved frames, unnamed shares and ZIPs, recovered items | Search for names built from variables and `?:` fallbacks, including in `core` | Partly |
| A percent sign before a space, like "100% se", was read as a format code and failed lint | Add `formatted="false"` to that string | Yes |
| A line typed into Kotlin began with a digit, so no check saw it ("1 file, encrypted", "8D spin") | Use string resources for these too | Yes |
| The same thing had two names, like the Chinese vault | Search the file for the other word before adding one | No |
| A Hindi verb was plural although the count could be one | Write "Label: count" | No |
| Decimals ignored the language, like "1.5 kHz" | Format with `NumberFormat` and `Words.locale()` | No |
| Punctuation was copied from English | Use the language's own full stop and quotes | No |
| A mark from another template style, like "{0}", showed on screen | Join text only the way the English string does | Yes |
| A space the English keeps at the end of a piece was dropped | Keep the double quotes and the space | Yes |
| A literal percent sign stopped a label matching its icon | `Words.english` reads `%%` as `%` | No |
| A sentence with a full stop was put inside brackets | Write "Label: value" instead | No |
| Two different words became one, like Files and Archives ("archivos"), or Fit and Adjust ("ajustar") | Choose a second word before starting | No |

| A `values-id` folder would never load; Android looks in `values-in` | Use the old code for the folder | Yes |
| Android 14 and older call Indonesian `in`, newer versions `id` | Use `AppLanguage.assetCode` before comparing or building a file name | No |
| Single words typed into a list, like "muted" on the video timeline, stayed English | Use string resources | Partly (`"word".takeIf`) |
| Speeds like "1.5x" and "0,25" ignored the decimal mark | Use `Words.number` | Partly (speed and ± buttons) |
| A button that shows a shorter word found it by English, and two translations matched | Keep those labels different from every other string | Yes |
| A counter word followed a size, like Chinese "12 MB items selected" | See what is shown above or before a sentence, not only the string | No |
| Russian "one" also covers 21 and 31, so a form without the number was wrong | Keep `%d` or `%1$s` in every form | Yes |
| A count joined to an English verb, like "5 files moved out", needs agreement | Word the piece so it works without a verb ending | No |
| "for %1$s" needs a different case of the count after it | Put the count after a colon | No |
| Size units typed into Kotlin stayed Latin (KB, MB) | Add the units in `core/Format.kt` and `Studio.kt` | No |
| Units after a value, like "Hz", "dB" or "s", were typed into Kotlin | Use the `z_unit_` strings | Yes |
| A countdown had no unit, though the other languages added one | Compare each number-bearing string with the finished languages | No |
| "They" in the Trash message could refer to one item | Word it without a pronoun | No |
| Dates used Traditional characters on a Traditional Chinese phone | `Words.locale()` keeps the phone's region only when the script matches too | No |

| A heading joined to a count in code, like "after" + "30 days", broke Turkish word order | Word the heading so the value can follow it | No |
| Percent signs and "m" for minutes were typed into Kotlin | Use `Words.percent` and `z_unit_minutes` | No |
| A template with no words matched other labels and removed their icon | `Words.table` skips it | No |

## Words used in Turkish

Vault: Kasa · Trash: Çöp kutusu · Archive: Arşiv · File: dosya · Folder: klasör · Memory card: hafıza kartı · Play: Oynat · Rotate: Döndür · Delete: Sil · Remove: Kaldır · Clear: Temizle · Move out: Dışarı taşı · Trim: Kırp · Crop: Kadrajla · Split: Böl · Undo: Geri al · Redo: Yinele · Cancel: İptal

## Words used in Indonesian

Vault: Brankas · Trash: Sampah · Archive: Arsip · File: file · Folder: folder · Memory card: kartu memori · Play: Putar · Rotate: Rotasi · Delete: Hapus · Remove: Singkirkan · Clear: Bersihkan · Move out: Keluarkan · Trim: Pangkas · Split: Pisahkan · Repeat: Pengulangan · Redo: Lakukan lagi

## Words used in Russian

Vault: Сейф · Trash: Корзина · Archive: Архив · File: файл · Folder: папка · Memory card: карта памяти · Play: Воспроизвести · Rotate: Повернуть · Delete: Удалить · Remove: Убрать · Clear: Очистить · Erase: Стереть · Move out: Вынести · Trim: Обрезка · Split: Разделить · Undo: Отменить · Redo: Повторить · Cancel: Отмена

# Planned languages

Swahili, Vietnamese, Italian, German, French and Thai have a tag, flag and name already. To release one, add its `values-*` strings and plurals, move its line from `planned` to `languages` in `ui/screens/Language.kt`, and map it in `AppLanguage.tag`.
