package app.avefiles

/** The core module has no Android resources, so its English is translated where it is shown. */
private val coreText = mapOf(
    "Images" to R.string.z_c0,
    "Videos" to R.string.z_c1,
    "Audio" to R.string.z_c2,
    "Documents" to R.string.z_c3,
    "Archives" to R.string.z_c4,
    "Apps" to R.string.z_c5,
    "Other" to R.string.z_c6,
    "Folders" to R.string.z_c7,
    "No extension" to R.string.z_c8,
    "Under 1 MB" to R.string.z_c9,
    "1 GB and over" to R.string.z_c10,
    "Recovered item" to R.string.z_c11,
    "Links are not copied" to R.string.z_c12,
    "Incomplete copy" to R.string.z_c13,
    "Not enough space" to R.string.z_c14,
    "Cannot create folder" to R.string.z_c15,
    "Unsafe entry" to R.string.z_c16,
    "No parent folder" to R.string.z_c17,
    "Cannot create the vault" to R.string.z_c18,
    "The file changed while moving" to R.string.z_c19,
    "Cannot keep the file" to R.string.z_c20,
    "Cannot use that folder" to R.string.z_c21,
    "Cannot name the file" to R.string.z_c22,
    "Cannot save the vault list" to R.string.z_c23,
    "Not a vault file" to R.string.z_c24,
    "Damaged vault file" to R.string.z_c25,
    "Damaged file or wrong key" to R.string.z_c26,
    "Extra text" to R.string.z_c27,
    "Unfinished string" to R.string.z_c28,
    "Bad escape" to R.string.z_c29,
    "Nested too deeply" to R.string.z_c30,
    "Missing value" to R.string.z_c31,
    "Unexpected character" to R.string.z_c32,
    "Expected a quoted name" to R.string.z_c33,
    "Normal" to R.string.z_p0,
    "Classical" to R.string.z_p1,
    "Dance" to R.string.z_p2,
    "Flat" to R.string.z_p3,
    "Folk" to R.string.z_p4,
    "Heavy Metal" to R.string.z_p5,
    "Hip Hop" to R.string.z_p6,
    "Jazz" to R.string.z_p7,
    "Pop" to R.string.z_p8,
    "Rock" to R.string.z_p9,
)

private val onLine = Regex("(.+) on line (\\d+)")

fun coreWords(text: String): String = coreText[text]?.let { Words.of(it) }
    ?: onLine.matchEntire(text)?.let { Words.of(R.string.z_line, coreWords(it.groupValues[1]), it.groupValues[2]) }
    ?: when {
        text == "Expected :" -> Words.of(R.string.z_colon)
        text.startsWith("Expected , or ") -> Words.of(R.string.z_comma, text.removePrefix("Expected , or "))
        text.startsWith("Cannot create ") -> Words.of(R.string.z_cannot_create, text.removePrefix("Cannot create "))
        text.startsWith("Cannot read ") -> Words.of(R.string.z_cannot_read, text.removePrefix("Cannot read "))
        else -> text
    }
