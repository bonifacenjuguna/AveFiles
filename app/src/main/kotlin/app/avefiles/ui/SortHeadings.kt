package app.avefiles.ui

import app.avefiles.coreWords

import android.text.format.DateUtils
import app.avefiles.core.Headings
import app.avefiles.core.SizeBands
import app.avefiles.core.SortOrder
import java.text.DateFormat
import java.util.Date

/** The heading a file sits under for the chosen order. */
fun sortHeading(
    order: SortOrder, name: String, extension: String, modified: Long, size: Long,
    today: String, yesterday: String, folder: Boolean = false,
): String = when (order) {
    SortOrder.NAME_AZ, SortOrder.NAME_ZA -> Headings.letter(name)
    SortOrder.TYPE_AZ, SortOrder.TYPE_ZA -> coreWords(Headings.type(extension, folder))
    SortOrder.LARGEST, SortOrder.SMALLEST -> if (folder) "" else coreWords(SizeBands.label(size))
    SortOrder.NEWEST, SortOrder.OLDEST -> when {
        DateUtils.isToday(modified) -> today
        DateUtils.isToday(modified + DateUtils.DAY_IN_MILLIS) -> yesterday
        else -> DateFormat.getDateInstance(DateFormat.LONG).format(Date(modified))
    }
}
