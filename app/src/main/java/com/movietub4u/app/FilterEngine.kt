package com.movietub4u.app

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * EasyList / uBlock style filter engine.
 * - Host rules (||domain^) -> HashSet, parent domains bhi check hote hain (fast)
 * - Path rules (||domain/path) aur plain rules -> limited substring list
 * - Exception rules (@@) hamesha jeet-te hain
 */
object FilterEngine {

    @Volatile private var blockHosts: Set<String> = emptySet()
    @Volatile private var allowHosts: Set<String> = emptySet()
    @Volatile private var blockPatterns: List<String> = emptyList()
    @Volatile private var allowPatterns: List<String> = emptyList()
    @Volatile private var started = false

    // File ka naam -> download URL
    private val LISTS = mapOf(
        "easylist.txt" to "https://easylist.to/easylist/easylist.txt",
        "easyprivacy.txt" to "https://easylist.to/easylist/easyprivacy.txt",
        "ublock.txt" to "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt"
    )

    private const val UPDATE_INTERVAL_MS = 3L * 24 * 60 * 60 * 1000 // 3 din
    private const val MAX_PATTERNS = 6000 // zyada rakhoge to app slow hoga

    /** App start par ek baar call karo (background thread me kaam karta hai). */
    fun load(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        Thread {
            rebuild(app)
            val prefs = app.getSharedPreferences("adblock", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (now - prefs.getLong("last_update", 0L) > UPDATE_INTERVAL_MS) {
                if (download(app)) {
                    prefs.edit().putLong("last_update", now).apply()
                    rebuild(app)
                }
            }
        }.start()
    }

    fun isBlocked(lowerUrl: String, host: String): Boolean {
        val noScheme = lowerUrl.substringAfter("://")
        val ah = allowHosts
        val ap = allowPatterns
        if (matchesHost(ah, host) || ap.any { noScheme.contains(it) }) return false
        val bh = blockHosts
        if (matchesHost(bh, host)) return true
        val bp = blockPatterns
        return bp.any { noScheme.contains(it) }
    }

    private fun matchesHost(set: Set<String>, host: String): Boolean {
        var h = host
        while (true) {
            if (set.contains(h)) return true
            val idx = h.indexOf('.')
            if (idx < 0) return false
            h = h.substring(idx + 1)
        }
    }

    // ---------- loading / parsing ----------

    private fun readList(context: Context, name: String): List<String> {
        return try {
            val f = File(context.filesDir, "filters/$name")
            if (f.exists()) f.readLines()
            else context.assets.open(name).bufferedReader().use { it.readLines() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun rebuild(context: Context) {
        val bh = HashSet<String>()
        val ah = HashSet<String>()
        val bp = ArrayList<String>()
        val ap = ArrayList<String>()
        for (name in LISTS.keys) {
            for (raw in readList(context, name)) parse(raw, bh, ah, bp, ap)
        }
        blockHosts = bh
        allowHosts = ah
        blockPatterns = bp
        allowPatterns = ap
    }

    private fun parse(
        raw: String,
        bh: HashSet<String>, ah: HashSet<String>,
        bp: ArrayList<String>, ap: ArrayList<String>
    ) {
        var line = raw.trim()
        if (line.isEmpty() || line[0] == '!' || line[0] == '[') return

        // Cosmetic / scriptlet rules skip (hum apna CSS use karte hain)
        if (line.contains("##") || line.contains("#@#") || line.contains("#?#") ||
            line.contains("#\$#") || line.contains("#%#")
        ) return

        val isAllow = line.startsWith("@@")
        if (isAllow) line = line.substring(2)

        // Options (domain=, csp, popup, etc.) wale complex rules skip
        val dollar = line.lastIndexOf('$')
        if (dollar >= 0) {
            val opts = line.substring(dollar + 1)
            if (opts.contains("domain=") || opts.contains("csp") || opts.contains("redirect") ||
                opts.contains("removeparam") || opts.contains("badfilter") ||
                opts.contains("document") || opts.contains("generichide") ||
                opts.contains("elemhide") || opts.contains("popup") ||
                opts.contains("header") || opts.contains("replace")
            ) return
            line = line.substring(0, dollar)
        }
        if (line.isEmpty()) return
        if (line.length > 2 && line.startsWith("/") && line.endsWith("/")) return // regex skip

        val hostSet = if (isAllow) ah else bh
        val patList = if (isAllow) ap else bp

        if (line.startsWith("||")) {
            val body = line.substring(2)
            var end = body.indexOfAny(charArrayOf('^', '/', '*', '?', ':', '|'))
            if (end < 0) end = body.length
            val host = body.substring(0, end).lowercase()
            if (host.isEmpty() || !host.contains('.')) return
            val rest = body.substring(end)
            if (rest.isEmpty() || rest == "^" || rest == "^|" || rest == "|") {
                hostSet.add(host)
            } else if (!rest.contains('*') && rest.length > 3 && patList.size < MAX_PATTERNS) {
                patList.add((host + rest).replace("^", "").replace("|", ""))
            }
        } else {
            var p = line.removePrefix("|").removeSuffix("|")
            p = p.substringAfter("://")
            if (p.contains('*') || p.length < 8 || patList.size >= MAX_PATTERNS) return
            patList.add(p.replace("^", "").lowercase())
        }
    }

    private fun download(context: Context): Boolean {
        var ok = false
        val dir = File(context.filesDir, "filters").apply { mkdirs() }
        for ((name, link) in LISTS) {
            try {
                val conn = URL(link).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                if (conn.responseCode == 200) {
                    val tmp = File(dir, "$name.tmp")
                    conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                    tmp.renameTo(File(dir, name))
                    ok = true
                }
                conn.disconnect()
            } catch (e: Exception) {
            }
        }
        return ok
    }
}
