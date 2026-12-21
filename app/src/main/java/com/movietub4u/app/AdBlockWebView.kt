package com.movietub4u.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Message
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Use:  AdBlockWebView.setup(webView)   // loadUrl se pehle
 *
 * Agar tumhare paas already apna WebViewClient/WebChromeClient hai,
 * to unke andar ke functions apne client me merge kar lena.
 */
object AdBlockWebView {

    @SuppressLint("SetJavaScriptEnabled")
    fun setup(webView: WebView) {
        FilterEngine.load(webView.context)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false // bina gesture popup band
        }

        // JS ko page ke bilkul start par inject karo (popups se pehle)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavascript(webView, AdBlocker.AD_SHIELD_JS, setOf("*"))
        }

        webView.webViewClient = AdBlockClient()
        webView.webChromeClient = AdBlockChromeClient()
    }

    private class AdBlockClient : WebViewClient() {

        // Har sub-resource (script, iframe, image, xhr) yahan check hota hai
        override fun shouldInterceptRequest(
            view: WebView, request: WebResourceRequest
        ): WebResourceResponse? {
            if (request.isForMainFrame) return null
            return if (AdBlocker.shouldBlock(request.url.toString(), request.url.host))
                AdBlocker.emptyResponse() else null
        }

        // Page navigation / redirects
        override fun shouldOverrideUrlLoading(
            view: WebView, request: WebResourceRequest
        ): Boolean {
            val host = request.url.host
            if (AdBlocker.shouldBlock(request.url.toString(), host)) return true

            // Bina user click ke external redirect = popunder/redirect ad
            if (!request.hasGesture() && request.isRedirect && host != null &&
                !AdBlocker.isAllowedHost(host)
            ) {
                val currentHost = android.net.Uri.parse(view.url ?: "").host
                if (host != currentHost) return true
            }
            return false
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            // Fallback agar DOCUMENT_START_SCRIPT supported nahi hai
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                view.evaluateJavascript(AdBlocker.AD_SHIELD_JS, null)
            }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            view.evaluateJavascript(AdBlocker.AD_SHIELD_JS, null) // safe: dobara nahi chalta
        }
    }

    private class AdBlockChromeClient : WebChromeClient() {

        // window.open / target=_blank
        override fun onCreateWindow(
            view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message
        ): Boolean {
            if (!isUserGesture) return false // bina click ke popup block

            val temp = WebView(view.context)
            temp.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    v: WebView, request: WebResourceRequest
                ): Boolean {
                    val host = request.url.host
                    val url = request.url.toString()
                    // Sirf allowed (apni site) ke links main WebView me kholo
                    if (host != null && AdBlocker.isAllowedHost(host) &&
                        !AdBlocker.shouldBlock(url, host)
                    ) {
                        view.post { view.loadUrl(url) }
                    }
                    v.destroy()
                    return true
                }
            }
            val transport = resultMsg.obj as WebView.WebViewTransport
            transport.webView = temp
            resultMsg.sendToTarget()
            return true
        }
    }
}
