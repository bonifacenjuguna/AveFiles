package app.avefiles.core

/** What Android says about one web address an app claims. UNKNOWN where it will not say. */
enum class LinkState { VERIFIED, CHOSEN, UNVERIFIED, UNKNOWN }

data class WebLink(val host: String, val state: LinkState)

/** One intent filter from an app's manifest, as far as links are concerned. */
data class LinkFilter(val actions: Set<String>, val categories: Set<String>, val schemes: Set<String>, val hosts: Set<String>)

/** Which links an app opens. Nothing here needs Android. */
object AppLinks {
    private val web = setOf("http", "https")
    // Not links anyone taps.
    private val plain = setOf("file", "content", "package", "data")

    private fun openers(filters: List<LinkFilter>) = filters.filter {
        "android.intent.action.VIEW" in it.actions && "android.intent.category.BROWSABLE" in it.categories
    }

    /** The web addresses declared. A browser names no address, so it adds none. */
    fun hosts(filters: List<LinkFilter>): Set<String> =
        openers(filters).filter { f -> f.schemes.any { it in web } }.flatMap { it.hosts }.filter { it.isNotBlank() && it != "*" }.toSet()

    /** The app's own kinds of link, such as "myapp". */
    fun schemes(filters: List<LinkFilter>): List<String> =
        openers(filters).flatMap { it.schemes }.filterNot { it in web || it in plain || it.isBlank() }.distinct().sorted()

    /** The declared addresses with Android's word on each: verified first, then chosen, then the rest. */
    fun merge(declared: Set<String>, states: Map<String, LinkState>?): List<WebLink> =
        (declared + states?.keys.orEmpty())
            .map { WebLink(it, if (states == null) LinkState.UNKNOWN else states[it] ?: LinkState.UNVERIFIED) }
            .sortedWith(compareBy<WebLink> { it.state }.thenBy { it.host })
}
