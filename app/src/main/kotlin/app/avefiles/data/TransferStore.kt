package app.avefiles.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What to transfer. Saved as a routine when the person asks. */
data class TransferSpec(
    val from: String,
    val to: String,
    val kinds: Set<String> = emptySet(),
    val folders: Set<String> = emptySet(),
    val files: Set<String> = emptySet(),
    val move: Boolean = false,
    val verify: Boolean = false,
    val dates: Boolean = false,
    val sync: Boolean = false,
    val freeUp: Boolean = false,
)

data class TransferRecord(val time: Long, val label: String, val sent: Int, val bytes: Long, val failed: Int)

/** Routines and history, kept on the phone only. */
object TransferStore {
    private fun prefs(context: Context) = context.getSharedPreferences("transfer", Context.MODE_PRIVATE)

    private fun read(context: Context, key: String): List<JSONObject> = runCatching {
        val array = JSONArray(prefs(context).getString(key, "[]"))
        List(array.length()) { array.getJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun write(context: Context, key: String, items: List<JSONObject>) =
        prefs(context).edit().putString(key, JSONArray(items).toString()).apply()

    private fun set(json: JSONObject, key: String): Set<String> {
        val array = json.optJSONArray(key) ?: return emptySet()
        return List(array.length()) { array.getString(it) }.toSet()
    }

    fun routines(context: Context): List<TransferSpec> = read(context, "routines").map {
        TransferSpec(
            it.getString("from"), it.getString("to"), set(it, "kinds"), set(it, "folders"), set(it, "files"),
            it.optBoolean("move"), it.optBoolean("verify"), it.optBoolean("dates"), it.optBoolean("sync"), it.optBoolean("freeUp"),
        )
    }

    fun saveRoutines(context: Context, routines: List<TransferSpec>) = write(
        context, "routines",
        routines.distinct().map {
            JSONObject().put("from", it.from).put("to", it.to).put("kinds", JSONArray(it.kinds)).put("folders", JSONArray(it.folders))
                .put("files", JSONArray(it.files)).put("move", it.move).put("verify", it.verify).put("dates", it.dates)
                .put("sync", it.sync).put("freeUp", it.freeUp)
        },
    )

    fun history(context: Context): List<TransferRecord> = read(context, "history").map {
        TransferRecord(it.getLong("time"), it.getString("label"), it.getInt("sent"), it.getLong("bytes"), it.getInt("failed"))
    }

    fun record(context: Context, label: String, sent: Int, bytes: Long, failed: Int) {
        val entry = JSONObject().put("time", System.currentTimeMillis()).put("label", label).put("sent", sent).put("bytes", bytes).put("failed", failed)
        write(context, "history", (listOf(entry) + read(context, "history")).take(100))
    }

    /** True for FAT32, which cannot hold a file of 4 GB or more. False when Android will not say. */
    fun isFat32(root: String): Boolean = runCatching {
        File("/proc/mounts").readLines().map { it.split(' ') }
            .any { it.size > 2 && it[1].endsWith("/" + File(root).name) && it[2] in setOf("vfat", "msdos") }
    }.getOrDefault(false)
}
