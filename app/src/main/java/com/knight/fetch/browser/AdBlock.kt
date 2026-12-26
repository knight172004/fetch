package com.knight.fetch.browser

import android.content.Context
import java.net.URI

class AdBlocker(context: Context) {
    private val hosts: Set<String> = buildSet {
        addAll(BUILT_IN)
        try {
            context.assets.open("blocklist.txt").bufferedReader().useLines { lines ->
                lines.map { it.trim().lowercase() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .forEach { add(it) }
            }
        } catch (ignored: Throwable) {
        }
    }

    fun isBlocked(url: String): Boolean {
        val host = hostOf(url) ?: return false
        if (host.isEmpty()) return false
        if (hosts.contains(host)) return true
        var index = host.indexOf('.')
        while (index in 0 until host.length - 1) {
            val suffix = host.substring(index + 1)
            if (hosts.contains(suffix)) return true
            index = host.indexOf('.', index + 1)
        }
        return false
    }

    private fun hostOf(url: String): String? = try {
        URI(url).host?.lowercase()
    } catch (ignored: Throwable) {
        null
    }

    companion object {
        private val BUILT_IN = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "googletagservices.com", "googletagmanager.com", "adservice.google.com",
            "ads.yahoo.com", "adnxs.com", "rubiconproject.com", "pubmatic.com",
            "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "revcontent.com",
            "scorecardresearch.com", "quantserve.com", "moatads.com", "adcolony.com",
            "applovin.com", "unityads.unity3d.com", "vungle.com", "chartboost.com",
            "inmobi.com", "startappservice.com", "mopub.com", "smartadserver.com",
            "adform.net", "casalemedia.com", "openx.net", "33across.com", "sharethrough.com",
            "teads.tv", "spotxchange.com", "springserve.com", "bidswitch.net",
            "popads.net", "popcash.net", "propellerads.com", "onclickads.net",
            "exoclick.com", "juicyads.com", "trafficjunky.net", "adsterra.com",
            "hilltopads.net", "mgid.com", "zedo.com", "adblade.com", "yieldmo.com",
            "sovrn.com", "gumgum.com", "indexww.com", "triplelift.com", "districtm.io",
            "amazon-adsystem.com", "media.net", "adroll.com", "bidr.io", "bluekai.com",
            "krxd.net", "demdex.net", "everesttech.net", "omtrdc.net", "2o7.net",
            "hotjar.com", "fullstory.com", "mouseflow.com", "clarity.ms",
            "branch.io", "appsflyer.com", "adjust.com", "kochava.com", "singular.net",
        )
    }
}
