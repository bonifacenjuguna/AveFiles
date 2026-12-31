package app.avefiles

import android.content.Context
import app.avefiles.core.Backup
import app.avefiles.data.Options
import app.avefiles.data.Preferences
import app.avefiles.data.SettingsFile
import app.avefiles.data.TagStore
import app.avefiles.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The parts the person switched off. */
fun backupLeft(): Set<Backup.Part> = Options.backupLeft.split(',').mapNotNull { name -> Backup.Part.entries.firstOrNull { it.name == name } }.toSet()

/** Writes the chosen parts to Download. False when it could not be written. */
suspend fun AveFilesViewModel.backUp(context: Context): Boolean {
    val lists = JSONObject()
    player.library.playlists.forEach { (name, songs) -> lists.put(name, JSONArray(songs)) }
    val values = Options.export() + mapOf(
        "dark" to (themeMode != ThemeMode.LIGHT).toString(),
        "amoled" to amoled.toString(),
        "follow_phone" to followPhone.toString(),
        "haptics" to Preferences(context).haptics.toString(),
        "reduce_motion" to reduceMotion.toString(),
        "show_hidden" to showHidden.toString(),
        "x.playlists" to lists.toString(),
        "x.liked" to favorites.joinToString("\n"),
        "x.tags" to TagStore.book.encode(),
    )
    val chosen = Backup.chosen(values, backupLeft())
    return chosen.isNotEmpty() && withContext(Dispatchers.IO) { SettingsFile.write(chosen) }
}

/** The weekly or monthly backup, taken when the app is opened. Nothing runs in the background. */
suspend fun AveFilesViewModel.backUpIfDue(context: Context) {
    val last = withContext(Dispatchers.IO) { SettingsFile.savedAt() }
    if (Backup.due(Options.backupEvery, last, System.currentTimeMillis())) backUp(context)
}
