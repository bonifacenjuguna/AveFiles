package app.avefiles.core

import java.io.File

enum class NameProblem { EMPTY, BAD_CHARACTER, RESERVED, TOO_LONG }

object FileNames {
    // Shared storage behaves like a FAT volume and rejects these.
    private const val FORBIDDEN = "/\\:*?\"<>|"

    fun problem(name: String): NameProblem? = when {
        name.isBlank() -> NameProblem.EMPTY
        name == "." || name == ".." -> NameProblem.RESERVED
        name.any { it in FORBIDDEN || it.code < 32 } -> NameProblem.BAD_CHARACTER
        name.toByteArray(Charsets.UTF_8).size > 255 -> NameProblem.TOO_LONG
        else -> null
    }

    /** Where the editable part ends, so renaming keeps the extension unselected. */
    fun stemLength(name: String, isFolder: Boolean): Int {
        val extension = if (isFolder) "" else FileKinds.extensionOf(name)
        return if (extension.isEmpty()) name.length else name.length - extension.length - 1
    }

    /** "photo.jpg", then "photo (1).jpg", until the name is free inside [folder]. */
    fun free(folder: File, name: String, isFolder: Boolean): File {
        var candidate = File(folder, name)
        val cut = stemLength(name, isFolder)
        // A copy of "photo (1)" becomes "photo (2)", not "photo (1) (1)". Years such as (2019) are left alone.
        val numbered = Regex(" \\((\\d{1,2})\\)$").find(name.substring(0, cut))
        val stem = name.substring(0, numbered?.range?.first ?: cut)
        var number = numbered?.let { it.groupValues[1].toInt() + 1 } ?: 1
        while (candidate.exists()) {
            candidate = File(folder, "$stem ($number)${name.substring(cut)}")
            number++
        }
        return candidate
    }
}
