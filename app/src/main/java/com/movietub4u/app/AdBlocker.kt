package com.movietub4u.app

import android.net.Uri

object AdBlocker {
    private val AD_DOMAINS = setOf(
        // Betting & Gambling Popups
        "kixo9", "bet365", "1xbet", "parimatch", "lottery", "casinogames", "cricketbet",
        "dafabet", "melbet", "stake.com", "mostbet", "fairplay", "jeetwin", "babu88",
        
        // Ad Networks & Popunders
        "doubleclick", "googlesyndication", "adnxs", "popads", "popcash",
        "propellerads", "exoclick", "trafficjunky", "adsterra", "hilltopads",
        "clickadu", "adcash", "disqus", "mgid", "outbrain", "taboola",
        "realsrv", "tsyndicate", "deloton", "ontag", "highperformancegate",
        "monetag", "a-ads", "richads", "admaven", "galaksion", "zeropark",
        "adbtc", "yllix", "coinzilla", "clicksor", "bidvertiser"
    )

    fun isAd(url: String?): Boolean {
        if (url == null) return false
        val lower = url.lowercase()

        // Block malicious schemes
        if (lower.startsWith("intent://play.google.com") || lower.startsWith("market://")) {
            return true
        }

        val uri = try { Uri.parse(url) } catch (e: Exception) { return false }
        val host = uri.host?.lowercase() ?: return false

        return AD_DOMAINS.any { domain -> host.contains(domain) || lower.contains(domain) }
    }

    // Powerful JS to remove invisible overlay ad traps & popups
    val AD_STRIPPER_JS = """
        (function() {
            try {
                window.open = function() { return null; };
                var killSelectors = [
                    'iframe[src*="ad"]', 'iframe[src*="pop"]', 'iframe[src*="bet"]',
                    'div[id*="pop"]', 'div[class*="pop"]', 'div[class*="ad-"]',
                    'div[style*="z-index: 2147483647"]', 'div[style*="z-index: 999999"]',
                    'div[style*="z-index:999999"]', 'a[href*="kixo"]', 'a[href*="1xbet"]'
                ];
                killSelectors.forEach(function(sel) {
                    document.querySelectorAll(sel).forEach(function(el) {
                        if (el && el.parentNode) { el.parentNode.removeChild(el); }
                    });
                });
            } catch(e) {}
        })();
    """.trimIndent()
}
