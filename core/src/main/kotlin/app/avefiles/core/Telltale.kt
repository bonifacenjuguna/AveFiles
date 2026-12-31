package app.avefiles.core

/** File names that say what is inside to anyone glancing at the screen. */
object Telltale {
    private val words = setOf("passport", "aadhaar", "aadhar", "statement", "password", "passwords", "salary", "payslip",
        "licence", "license", "insurance", "medical", "prescription", "otp", "cvv", "bank", "tax")
    private val kinds = setOf("pdf", "jpg", "jpeg", "png", "webp", "doc", "docx", "xls", "xlsx", "txt")

    fun word(name: String): String? =
        if (name.substringAfterLast('.', "").lowercase() !in kinds) null
        else name.substringBeforeLast('.').lowercase().split(Regex("[^a-z]+")).firstOrNull { it in words }
}
