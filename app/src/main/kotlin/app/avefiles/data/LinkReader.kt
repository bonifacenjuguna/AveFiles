package app.avefiles.data

import android.content.Context
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.content.res.XmlResourceParser
import android.os.Build
import app.avefiles.core.AppLinks
import app.avefiles.core.LinkFilter
import app.avefiles.core.LinkState
import app.avefiles.core.WebLink
import org.xmlpull.v1.XmlPullParser

/** [allowed] is the "open supported links" switch, or null where Android does not say. */
class LinkInfo(val web: List<WebLink>, val schemes: List<String>, val allowed: Boolean?)

/**
 * The links an app opens. The addresses come from its manifest. Whether each is verified comes
 * from Android 12 and later, and some phones refuse to tell another app, so both can stand alone.
 */
object LinkReader {
    private const val ANDROID = "http://schemas.android.com/apk/res/android"

    fun read(context: Context, id: String): LinkInfo {
        val filters = runCatching { filters(context, id) }.getOrDefault(emptyList())
        var allowed: Boolean? = null
        var states: Map<String, LinkState>? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching {
            val state = context.getSystemService(DomainVerificationManager::class.java).getDomainVerificationUserState(id)
            if (state != null) {
                allowed = state.isLinkHandlingAllowed
                states = state.hostToStateMap.mapValues {
                    when (it.value) {
                        DomainVerificationUserState.DOMAIN_STATE_VERIFIED -> LinkState.VERIFIED
                        DomainVerificationUserState.DOMAIN_STATE_SELECTED -> LinkState.CHOSEN
                        else -> LinkState.UNVERIFIED
                    }
                }
            }
        }
        return LinkInfo(AppLinks.merge(AppLinks.hosts(filters), states), AppLinks.schemes(filters), allowed)
    }

    /** Every intent filter in the app's base manifest. */
    private fun filters(context: Context, id: String): List<LinkFilter> {
        val resources = context.packageManager.getResourcesForApplication(id)
        val assets = context.createPackageContext(id, 0).assets
        // Several manifests are loaded side by side (Android's own among them), so find this app's.
        for (cookie in 1..64) {
            val parser = runCatching { assets.openXmlResourceParser(cookie, "AndroidManifest.xml") }.getOrNull() ?: continue
            try {
                val found = parse(parser, id) { res -> runCatching { resources.getString(res) }.getOrNull() }
                if (found != null) return found
            } finally {
                parser.close()
            }
        }
        return emptyList()
    }

    /** Null when the manifest belongs to another package. */
    private fun parse(parser: XmlResourceParser, id: String, text: (Int) -> String?): List<LinkFilter>? {
        fun value(name: String): String? {
            val res = parser.getAttributeResourceValue(ANDROID, name, 0)
            return if (res != 0) text(res) else parser.getAttributeValue(ANDROID, name)
        }
        val out = ArrayList<LinkFilter>()
        var actions = HashSet<String>()
        var categories = HashSet<String>()
        var schemes = HashSet<String>()
        var hosts = HashSet<String>()
        var inside = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) when (parser.name) {
                "manifest" -> if (parser.getAttributeValue(null, "package") != id) return null
                "intent-filter" -> {
                    inside = true
                    actions = HashSet(); categories = HashSet(); schemes = HashSet(); hosts = HashSet()
                }
                "action" -> if (inside) value("name")?.let(actions::add)
                "category" -> if (inside) value("name")?.let(categories::add)
                "data" -> if (inside) {
                    value("scheme")?.let(schemes::add)
                    value("host")?.let(hosts::add)
                }
            } else if (event == XmlPullParser.END_TAG && parser.name == "intent-filter") {
                inside = false
                out += LinkFilter(actions, categories, schemes, hosts)
            }
            event = parser.next()
        }
        return out
    }
}
