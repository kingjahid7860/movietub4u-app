package com.movietub4u.app

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

object AdBlocker {

    // Ye hosts KABHI block nahi honge (substring match). Apni site + apne ads yahan daalo.
    private val ALLOW_HOSTS = setOf(
        "movietub4u"
        // "tumhara-ad-domain.com",
    )

    // Video player iframe ke hosts (suffix match). Jo player tumhari site use karti hai wo daalo.
    // Debug log se pata chalega kaun sa host block ho raha hai.
    private val PLAYER_HOSTS = setOf<String>(
        // "player.example.com",
    )

    // Betting/gambling: host me ye naam ho to seedha block
    private val BAD_KEYWORDS = setOf(
        "1xbet", "bet365", "parimatch", "lotus365", "laser247", "dafabet", "melbet",
        "mostbet", "jeetwin", "babu88", "1win", "betway", "kixo", "cricbaba",
        "radheexchange", "winzo", "teenpatti"
    )

    const val DEBUG = true

    fun isAllowedHost(host: String): Boolean {
        val h = host.lowercase()
        return ALLOW_HOSTS.any { h.contains(it) } || PLAYER_HOSTS.any { h == it || h.endsWith(".$it") }
    }

    // Purane code se compatibility: AdBlocker.isAd(url) ab bhi chalega
    fun isAd(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = try { Uri.parse(url).host } catch (e: Exception) { null }
        return shouldBlock(url, host)
    }

    fun shouldBlock(url: String, host: String?): Boolean {
        val lower = url.lowercase()

        // Rogue Play Store / app intents
        if (lower.startsWith("intent:") || lower.startsWith("market:")) return true

        if (host == null) return false
        val h = host.lowercase()
        if (isAllowedHost(h)) return false

        if (lower.contains("download_apk") || lower.substringBefore('?').endsWith(".apk")) return true
        if (BAD_KEYWORDS.any { h.contains(it) }) return log(url, "keyword")
        if (FilterEngine.isBlocked(lower, h)) return log(url, "filter")
        return false
    }

    private val recent = java.util.ArrayDeque<String>()

    fun recentBlocked(): List<String> = synchronized(recent) { recent.toList() }

    private fun log(url: String, why: String): Boolean {
        if (DEBUG) {
            val h = try { Uri.parse(url).host } catch (e: Exception) { null }
            val label = (h ?: url) + " [" + why + "]"
            synchronized(recent) {
                recent.remove(label)
                recent.addFirst(label)
                while (recent.size > 8) recent.removeLast()
            }
            android.util.Log.d("AdBlocker", "BLOCKED ($why): $url")
        }
        return true
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse(
            "text/plain", "utf-8", 403, "Blocked", emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )

    // Document-start par inject hota hai. Idempotent hai (dobara chalne par kuch nahi karta).
    val AD_SHIELD_JS = """
        (function() {
          try {
            if (window.__m4u_shield) return;
            window.__m4u_shield = true;

            var INTERNAL = ['movietub4u'];
            function isInternalHost(h) {
              for (var i = 0; i < INTERNAL.length; i++) { if (h.indexOf(INTERNAL[i]) !== -1) return true; }
              return false;
            }
            function hostOf(u) { try { return new URL(u, location.href).hostname; } catch (e) { return ''; } }
            function okTarget(u) { var h = hostOf(u); return h === location.hostname || isInternalHost(h); }

            // 1. Real user gesture track karo
            var lastGesture = 0;
            ['click', 'touchend', 'keydown'].forEach(function(t) {
              document.addEventListener(t, function(e) { if (e.isTrusted) lastGesture = Date.now(); }, true);
            });

            // 2. window.open: sirf user click ke baad.
            //    Tumhari site par (Watch button) koi bhi link khulega, lekin wo app ke
            //    URL filter se guzarta hai. Dusri sites par sirf same-site link.
            window.open = function(u) {
              if (u && Date.now() - lastGesture < 1500 &&
                  (isInternalHost(location.hostname) || okTarget(String(u)))) {
                location.href = String(u);
              }
              return null;
            };

            // 4. Cosmetic CSS (specific selectors only, video iframe ko nahi chhoota)
            var css = [
              'ins.adsbygoogle', '.adsbygoogle', '[id^="google_ads"]', '[id^="div-gpt-ad"]',
              'iframe[src*="doubleclick"]', 'iframe[src*="googlesyndication"]',
              'iframe[src*="adsterra"]', 'iframe[src*="popads"]', 'iframe[src*="exoclick"]',
              'a[href*="1xbet"]', 'a[href*="bet365"]', 'a[href*="casino"]'
            ].join(',') + '{display:none!important;visibility:hidden!important}';
            function addCss() {
              var s = document.createElement('style');
              s.textContent = css;
              (document.head || document.documentElement).appendChild(s);
            }
            addCss();

            // 5. Full-screen invisible/ad overlays hatao (player wale nahi)
            function killOverlays() {
              if (document.fullscreenElement || !document.body) return;
              var vw = window.innerWidth, vh = window.innerHeight;
              var kids = document.body.children;
              for (var i = kids.length - 1; i >= 0; i--) {
                var el = kids[i];
                var cs = getComputedStyle(el);
                if (cs.position !== 'fixed' && cs.position !== 'absolute') continue;
                if ((parseInt(cs.zIndex) || 0) < 1000) continue;
                var r = el.getBoundingClientRect();
                if (r.width < vw * 0.7 || r.height < vh * 0.7) continue;
                if (el.querySelector('video, iframe[allowfullscreen], .jwplayer, .plyr, .video-js')) continue;
                el.parentNode && el.parentNode.removeChild(el);
              }
            }
            var timer = null;
            function schedule() {
              if (timer) return;
              timer = setTimeout(function() { timer = null; killOverlays(); }, 300);
            }
            new MutationObserver(schedule).observe(document.documentElement, { childList: true, subtree: true });
          } catch (err) {}
        })();
    """.trimIndent()
}
