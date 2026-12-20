package com.movietub4u.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import java.io.ByteArrayInputStream

class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var rootLayout: FrameLayout
    private lateinit var loadingOverlay: LinearLayout
    private val START_URL = "https://movietub4u.vercel.app/"
    private var lastSafeInternalUrl: String = START_URL
    private val handler = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // 1. AMOLED Dark Root Container
        rootLayout = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0A0A0A"))
        }

        // 2. Hardware Accelerated WebView
        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0A0A0A"))
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }

        setupWebViewSettings()
        setupClients()
        setupInAppDownloader()

        // 3. Branded M4U Animated Loader
        createLoadingOverlay()

        rootLayout.addView(webView)
        rootLayout.addView(loadingOverlay)
        setContentView(rootLayout)

        // Check Connection
        if (!isNetworkAvailable()) {
            showOfflineScreen()
        } else {
            showLoading()
            webView.loadUrl(START_URL)
        }
    }

    private fun setupWebViewSettings() {
        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.allowFileAccess = true
        s.mediaPlaybackRequiresUserGesture = false

        // Lock Viewport to 100% Mobile (No 300% zoom overflow)
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.setSupportZoom(false)
        s.builtInZoomControls = false
        s.displayZoomControls = false
        s.textZoom = 100

        // Security: Block Auto Popups
        s.javaScriptCanOpenWindowsAutomatically = false
        s.setSupportMultipleWindows(false)

        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.userAgentString = s.userAgentString + " Movietub4uApp/3.0 Mobile"

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
    }

    private fun createLoadingOverlay() {
        loadingOverlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0A0A0A"))
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )

            // Red Brand Logo "M4U"
            val brandLogo = TextView(context).apply {
                text = "M4U"
                textSize = 44f
                setTextColor(Color.parseColor("#EF4444"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }

            // Subtitle
            val subText = TextView(context).apply {
                text = "MOVIETUB4U PLAYER"
                textSize = 12f
                setTextColor(Color.parseColor("#F59E0B"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                letterSpacing = 0.25f
                setPadding(0, 8, 0, 24)
            }

            // Spinner Ring
            val spinner = ProgressBar(context).apply {
                indeterminateDrawable?.setTint(Color.parseColor("#EF4444"))
            }

            addView(brandLogo)
            addView(subText)
            addView(spinner)
        }
    }

    private fun showLoading() {
        loadingOverlay.visibility = View.VISIBLE
        loadingOverlay.alpha = 1f

        // Safety timeout: Auto-hide after 1.5s so screen is NEVER frozen black
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ hideLoading() }, 1500)
    }

    private fun hideLoading() {
        if (loadingOverlay.visibility == View.GONE) return
        val fadeOut = AlphaAnimation(1f, 0f).apply {
            duration = 200
            fillAfter = true
        }
        loadingOverlay.startAnimation(fadeOut)
        handler.postDelayed({
            loadingOverlay.visibility = View.GONE
        }, 200)
    }

    private fun downloadFile(url: String, userAgent: String? = null, contentDisposition: String? = null, mimetype: String? = null) {
        try {
            if (AdBlocker.isAd(url)) {
                Toast.makeText(this, "Ad blocked", Toast.LENGTH_SHORT).show()
                return
            }

            val filename = URLUtil.guessFileName(url, contentDisposition, mimetype)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setTitle(filename)
                setDescription("Downloading from Movietub4u...")
                if (!mimetype.isNullOrEmpty()) setMimeType(mimetype)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Movietub4u/$filename")

                // Pass cookies and referer so Pixeldrain/Cloud hosts don't throw hotlink error
                val cookies = CookieManager.getInstance().getCookie(url)
                if (!cookies.isNullOrEmpty()) addRequestHeader("Cookie", cookies)
                if (!userAgent.isNullOrEmpty()) addRequestHeader("User-Agent", userAgent)
                addRequestHeader("Referer", webView.url ?: START_URL)
            }

            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            Toast.makeText(this, "📥 Download started: $filename", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(this, "Download error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupInAppDownloader() {
        webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            downloadFile(url, userAgent, contentDisposition, mimetype)
        }
    }

    private fun setupClients() {
        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                url?.let {
                    if (isInternalUrl(it)) lastSafeInternalUrl = it
                }
                view?.evaluateJavascript(AdBlocker.AD_STRIPPER_JS, null)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                hideLoading()
                view?.evaluateJavascript(AdBlocker.AD_STRIPPER_JS, null)
                // Viewport guarantee
                view?.evaluateJavascript(
                    """
                    (function() {
                        var m = document.querySelector('meta[name="viewport"]');
                        if (!m) {
                            m = document.createElement('meta');
                            m.name = 'viewport';
                            document.head.appendChild(m);
                        }
                        m.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';
                        document.documentElement.style.overflowX = 'hidden';
                        document.body.style.overflowX = 'hidden';
                    })();
                    """.trimIndent(), null
                )
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url?.toString() ?: return null
                if (AdBlocker.isAd(url)) {
                    return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream("".toByteArray()))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return handleUrlNavigation(view, url)
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                return handleUrlNavigation(view, url)
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true && !isNetworkAvailable()) {
                    showOfflineScreen()
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress > 65) hideLoading()
            }
        }
    }

    private fun isInternalUrl(url: String): Boolean {
        return url.contains("movietub4u.vercel.app") || 
               url.contains("movietub4u.lovable.app") || 
               url.contains("movietub4u")
    }

    private fun handleUrlNavigation(view: WebView?, url: String): Boolean {
        // 1. Strict Ad Filter
        if (AdBlocker.isAd(url)) {
            return true
        }

        // 2. WhatsApp Direct
        if (url.startsWith("whatsapp:") || url.contains("wa.me") || url.contains("chat.whatsapp.com")) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(this, "WhatsApp is not installed", Toast.LENGTH_SHORT).show()
            }
            return true
        }

        // 3. Telegram Direct
        if (url.startsWith("tg:") || url.contains("t.me") || url.contains("telegram.me")) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(this, "Telegram is not installed", Toast.LENGTH_SHORT).show()
            }
            return true
        }

        // 4. In-App Direct Video/Archive Downloads
        val lower = url.lowercase()
        if (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".zip") || lower.endsWith(".7z") || lower.endsWith(".rar")) {
            downloadFile(url, webView.settings.userAgentString)
            return true
        }

        // 5. Internal Website Navigation (Fast SPA Transition - No Black Screen!)
        if (isInternalUrl(url)) {
            return false
        }

        // 6. External Safe Links (Watch Players, File Hosts)
        view?.loadUrl(url)
        return true
    }

    private fun showOfflineScreen() {
        hideLoading()
        val offlineHtml = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <style>
                    body { background: #0A0A0A; color: #FFF; font-family: sans-serif; text-align: center; padding: 40px 20px; }
                    .logo { color: #EF4444; font-size: 38px; font-weight: 900; letter-spacing: 2px; }
                    .status { color: #F59E0B; font-size: 18px; font-weight: bold; margin-top: 10px; }
                    p { color: #888; font-size: 13px; line-height: 1.5; margin: 15px 0 30px; }
                    .btn { display: block; width: 100%; max-width: 280px; margin: 12px auto; padding: 14px; border-radius: 12px; font-weight: bold; font-size: 14px; text-decoration: none; border: none; cursor: pointer; }
                    .btn-dl { background: #EF4444; color: #FFF; box-shadow: 0 0 15px rgba(239,68,68,0.5); }
                    .btn-retry { background: #222; color: #FFF; border: 1px solid #444; }
                </style>
            </head>
            <body>
                <div class="logo">M4U</div>
                <div class="status">⚡ YOU ARE OFFLINE</div>
                <p>Internet connection nahi mil raha hai.<br>Aap apni pehle se download ki gayi movies dekh sakte hain.</p>
                <button class="btn btn-dl" onclick="window.location.href='content://media/external/downloads'">📂 MY DOWNLOADS</button>
                <button class="btn btn-retry" onclick="window.location.reload()">🔄 RETRY CONNECTION</button>
            </body>
            </html>
        """.trimIndent()

        webView.loadDataWithBaseURL(null, offlineHtml, "text/html", "UTF-8", null)
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val net = cm.activeNetwork ?: return false
            val cap = cm.getNetworkCapabilities(net) ?: return false
            cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val cur = webView.url ?: ""
        // If user is trapped on an external ad or spam site, escape directly back to Movietub4u!
        if (!isInternalUrl(cur)) {
            webView.loadUrl(lastSafeInternalUrl)
        } else if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
