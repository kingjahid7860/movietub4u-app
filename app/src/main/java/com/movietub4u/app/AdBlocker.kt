package com.movietub4u.app

import android.net.Uri

object AdBlocker {
    // 80+ Major Betting, Gambling, Popup, and Malicious Ad Networks
    private val AD_DOMAINS = setOf(
        // Indian & Global Betting / Gambling
        "kixo", "1xbet", "bet365", "parimatch", "lotus365", "laser247", "dafabet",
        "melbet", "mostbet", "stake.com", "fairplay", "jeetwin", "babu88", "rummy",
        "teenpatti", "winzo", "junglee", "casinogames", "cricketbet", "cricket777",
        "lottery", "jackpot", "betway", "1win", "cricbaba", "radheexchange",

        // Aggressive Popunder & Click-jacking Ad Networks
        "doubleclick", "googlesyndication", "adnxs", "popads", "popcash",
        "propellerads", "exoclick", "trafficjunky", "adsterra", "hilltopads",
        "clickadu", "adcash", "disqus", "mgid", "outbrain", "taboola",
        "realsrv", "tsyndicate", "deloton", "ontag", "highperformancegate",
        "highrevenuenetwork", "alwingulla", "richaudience", "richads", "admaven",
        "galaksion", "zeropark", "adbtc", "yllix", "coinzilla", "clicksor",
        "bidvertiser", "clickguard", "onclick", "pemsrv", "trfcjunk", "adtrue",
        "vlitag", "inpagepush", "feedroll", "pubmatic", "openx", "rubiconproject",
        "smartadserver", "criteo", "zemanta", "revcontent", "chitika", "infolinks",
        "media.net", "adpushup", "sovrn", "sharethrough", "adblade"
    )

    fun isAd(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase()

        // 1. Block rogue Play Store intents / automatic APK downloads
        if (lower.startsWith("intent://play.google.com") ||
            lower.startsWith("market://") ||
            lower.contains("download_apk") ||
            lower.contains(".apk") && !lower.contains("movietub4u")) {
            return true
        }

        // 2. Block ad query signatures
        if (lower.contains("/ad/") || lower.contains("/ads/") ||
            lower.contains("popunder") || lower.contains("clickunder") ||
            lower.contains("affiliate_id") || lower.contains("utm_source=pop")) {
            return true
        }

        // 3. Domain Check
        val uri = try { Uri.parse(url) } catch (_: Exception) { return false }
        val host = uri.host?.lowercase() ?: return false

        return AD_DOMAINS.any { domain -> host.contains(domain) || lower.contains(domain) }
    }

    // Dynamic Ad-Shield JS: Allows internal Watch Links but destroys external popups & overlays
    val AD_SHIELD_JS = """
        (function() {
            try {
                var isInternal = window.location.hostname.indexOf('movietub4u') !== -1;

                if (isInternal) {
                    // On Movietub4u: Ensure Watch Online button opens smoothly inside the app
                    window.open = function(targetUrl) {
                        if (targetUrl && typeof targetUrl === 'string') {
                            window.location.href = targetUrl;
                        }
                        return window;
                    };
                } else {
                    // On External Download Sites (HubCloud, Pixeldrain, etc.):
                    // Neutralize popunder triggers
                    window.open = function() { return null; };

                    // Function to remove all deceptive overlays and betting banners
                    var stripAds = function() {
                        var selectors = [
                            'iframe[src*="ad"]', 'iframe[src*="pop"]', 'iframe[src*="bet"]',
                            'div[id*="pop"]', 'div[class*="pop"]', 'div[class*="ad-"]', 'div[id*="ad-"]',
                            'div[style*="2147483647"]', 'div[style*="999999"]', 'div[style*="99999"]',
                            'a[href*="bet"]', 'a[href*="casino"]', 'a[href*="kixo"]', 'a[href*="1xbet"]',
                            'div[class*="banner"]', 'div[id*="banner"]', 'ins.adsbygoogle',
                            'div[class*="overlay"]:not([id*="player"])'
                        ];
                        selectors.forEach(function(sel) {
                            document.querySelectorAll(sel).forEach(function(el) {
                                try { if (el && el.parentNode) el.parentNode.removeChild(el); } catch(e) {}
                            });
                        });
                    };

                    stripAds();

                    // Continuous shield: If ad scripts inject popups 2-3 seconds later, kill them immediately
                    if (!window.__m4u_shield_active) {
                        window.__m4u_shield_active = true;
                        var obs = new MutationObserver(function() {
                            stripAds();
                        });
                        obs.observe(document.documentElement, { childList: true, subtree: true });
                    }
                }
            } catch(err) {}
        })();
    """.trimIndent()
}
