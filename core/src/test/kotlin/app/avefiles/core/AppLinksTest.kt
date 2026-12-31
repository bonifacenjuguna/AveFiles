package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLinksTest {
    private fun filter(vararg schemes: String, hosts: Set<String> = emptySet(), browsable: Boolean = true) = LinkFilter(
        setOf("android.intent.action.VIEW"),
        if (browsable) setOf("android.intent.category.BROWSABLE") else emptySet(),
        schemes.toSet(), hosts,
    )

    @Test fun onlyBrowsableWebFiltersNameAddresses() {
        val filters = listOf(
            filter("https", hosts = setOf("a.com", "*")),
            filter("https", hosts = setOf("b.com"), browsable = false),
            filter("myapp", "content", hosts = setOf("open")),
        )
        assertEquals(setOf("a.com"), AppLinks.hosts(filters))
        assertEquals(listOf("myapp"), AppLinks.schemes(filters))
    }

    @Test fun verifiedComeFirst() {
        val merged = AppLinks.merge(setOf("c.com", "a.com"), mapOf("c.com" to LinkState.VERIFIED, "b.com" to LinkState.CHOSEN))
        assertEquals(listOf("c.com", "b.com", "a.com"), merged.map { it.host })
        assertEquals(LinkState.UNVERIFIED, merged.last().state)
    }

    @Test fun withoutAndroidsWordNothingIsClaimed() {
        assertEquals(listOf(WebLink("a.com", LinkState.UNKNOWN)), AppLinks.merge(setOf("a.com"), null))
    }
}
