package com.movietub4u.app

import android.net.Uri

object AdBlocker {
    // Satta, 18+, Pop-unders & Fake Redirect Ad Domains
    private val AD_DOMAINS = hashSetOf(
        "doubleclick.net", "googlesyndication.com", "adnxs.com",
        "popads.net", "popcash.net", "propellerads.com",
        "exoclick.com", "trafficjunky.com", "adsterra.com",
        "hilltopads.com", "clickadu.com", "adcash.com",
        "bet365", "1xbet", "parimatch", "lottery",
        "disqus.com", "mgid.com", "outbrain.com", "taboola.com"
    )

    fun isAd(url: String): Boolean {
        val lower = url.lowercase()
        val host = try {
            Uri.parse(url).host?.lowercase() ?: ""
        } catch (e: Exception) {
            ""
        }

        // 1. Block known ad/satta hosts
        for (ad in AD_DOMAINS) {
            if (host.contains(ad) || lower.contains(ad)) {
                return true
            }
        }

        // 2. Block direct intent/app store hijacking links
        if (lower.startsWith("intent:") || lower.startsWith("market:") || lower.startsWith("whatsapp:")) {
            return true
        }

        return false
    }
}
