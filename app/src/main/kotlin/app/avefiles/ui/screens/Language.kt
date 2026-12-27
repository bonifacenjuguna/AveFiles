package app.avefiles.ui.screens

import java.text.Collator
import app.avefiles.AppLanguage
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.avefiles.R
import app.avefiles.ui.icons.Glyphs
import java.util.Locale

/** A language AveFiles is written in. A new translation adds one line to [languages]. */
private class Language(val tag: String, @StringRes val label: Int, @DrawableRes val flag: Int)

// Shown in alphabetical order, so the order written here does not matter.
private val languages = listOf(
    Language(AppLanguage.BRITISH, R.string.language_english_gb, R.drawable.flag_gb),
    Language(AppLanguage.AMERICAN, R.string.language_english_us, R.drawable.flag_us),
    Language(AppLanguage.CHINESE_SIMPLIFIED, R.string.language_chinese_simplified, R.drawable.flag_cn),
    Language(AppLanguage.HINDI, R.string.language_hindi, R.drawable.flag_in),
    Language(AppLanguage.BENGALI, R.string.language_bengali, R.drawable.flag_bd),
    Language(AppLanguage.PORTUGUESE_BRAZIL, R.string.language_portuguese_brazil, R.drawable.flag_br),
    Language(AppLanguage.SPANISH, R.string.language_spanish, R.drawable.flag_es),
)

// To release one: add its strings, move its line into [languages] and map it in AppLanguage.tag.
private val planned = listOf(
    Language(AppLanguage.INDONESIAN, R.string.language_indonesian, R.drawable.flag_id),
    Language(AppLanguage.SWAHILI, R.string.language_swahili, R.drawable.flag_tz),
    Language(AppLanguage.TURKISH, R.string.language_turkish, R.drawable.flag_tr),
    Language(AppLanguage.VIETNAMESE, R.string.language_vietnamese, R.drawable.flag_vn),
    Language(AppLanguage.RUSSIAN, R.string.language_russian, R.drawable.flag_ru),
    Language(AppLanguage.ITALIAN, R.string.language_italian, R.drawable.flag_it),
    Language(AppLanguage.GERMAN, R.string.language_german, R.drawable.flag_de),
    Language(AppLanguage.FRENCH, R.string.language_french, R.drawable.flag_fr),
    Language(AppLanguage.THAI, R.string.language_thai, R.drawable.flag_th),
)

/** The words for the current choice, as shown in Settings. */
@Composable
internal fun languageLabel(choice: String): String =
    stringResource(languages.firstOrNull { it.tag == choice }?.label ?: R.string.language_device)

@Composable
internal fun LanguagePage(choice: String, choose: (String) -> Unit, close: () -> Unit) {
    val phone = AppLanguage.phone()
    val name = phone.getDisplayName(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
    val known = languages.any { Locale.forLanguageTag(it.tag).language == phone.language } &&
        (phone.language != "zh" || AppLanguage.simplifiedChinese(phone))
    var query by rememberSaveable { mutableStateOf("") }
    val collator = Collator.getInstance(app.avefiles.Words.locale())
    val shown = languages.map { it to stringResource(it.label) }
        .filter { it.second.contains(query.trim(), ignoreCase = true) }
        .sortedWith { one, other -> collator.compare(one.second, other.second) }
    val soon = planned.map { it to stringResource(it.label) }
        .filter { it.second.contains(query.trim(), ignoreCase = true) }
        .sortedWith { one, other -> collator.compare(one.second, other.second) }
    val awaited = planned.any {
        val locale = Locale.forLanguageTag(it.tag)
        locale.language == phone.language && (locale.country.isEmpty() || locale.country == phone.country)
    }
    val colors = MaterialTheme.colorScheme
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                ScreenHeader(stringResource(R.string.language), close, back = true)
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    Choice(
                        stringResource(R.string.language_device),
                        stringResource(
                            if (known) R.string.language_device_match else if (awaited) R.string.language_device_soon else R.string.language_device_other,
                            name,
                        ),
                        choice == AppLanguage.DEVICE, { choose(AppLanguage.DEVICE) },
                    ) { Icon(Glyphs.Globe, null, tint = colors.primary) }
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                    OutlinedTextField(
                        query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        placeholder = { Text(stringResource(R.string.language_search)) }, leadingIcon = { Icon(Glyphs.Search, null) },
                        singleLine = true, shape = CircleShape,
                    )
                    if (shown.isNotEmpty()) Text(
                        stringResource(R.string.language_all), Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.titleSmall, color = colors.primary,
                    )
                    shown.forEach { (language, label) ->
                        Choice(label, null, choice == language.tag, { choose(language.tag) }) {
                            Image(painterResource(language.flag), null, Modifier.size(32.dp, 16.dp).clip(RoundedCornerShape(2.dp)))
                        }
                    }
                    if (soon.isNotEmpty()) ComingSoon(soon)
                    if (shown.isEmpty() && soon.isEmpty()) Text(stringResource(R.string.language_none), Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                }
            }
        }
    }
}

/** Languages on the way, set apart in their own panel. Nothing here can be tapped. */
@Composable
private fun ComingSoon(items: List<Pair<Language, String>>) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceContainerLow).padding(vertical = 12.dp),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(stringResource(R.string.language_coming_soon), style = MaterialTheme.typography.titleMedium, color = colors.primary)
            Text(stringResource(R.string.language_coming_soon_note), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        items.forEach { (language, label) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics(mergeDescendants = true) { disabled() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                Image(painterResource(language.flag), null, Modifier.size(32.dp, 16.dp).clip(RoundedCornerShape(2.dp)), alpha = 0.75f)
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
                Text(
                    stringResource(R.string.language_soon),
                    Modifier.clip(CircleShape).background(colors.secondaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall, color = colors.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun Choice(title: String, note: String?, selected: Boolean, pick: () -> Unit, lead: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).selectable(selected, role = Role.RadioButton, onClick = pick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), Alignment.Center) { lead() }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        RadioButton(selected, onClick = null)
    }
}
