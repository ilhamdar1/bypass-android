package com.bypass.app

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class BrowserActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var urlLabel: TextView
    private var gateHost = ""
    private var startUrl = ""
    private var finished = false

    private val bg = Color.parseColor("#0B0F14")
    private val card = Color.parseColor("#111827")
    private val textMain = Color.parseColor("#E2E8F0")
    private val textDim = Color.parseColor("#94A3B8")

    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun box(color: Int, stroke: Int? = null, radius: Int = 12): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(color)
            if (stroke != null) setStroke(dp(1), stroke)
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val raw = intent.getStringExtra(EXTRA_URL)?.trim().orEmpty()
        if (raw.isEmpty()) {
            finish()
            return
        }
        val full = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
        startUrl = Resolver.unwrapRedirector(full)
        gateHost = Resolver.hostOf(startUrl)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(card)
            setPadding(dp(14), dp(10), dp(10), dp(10))
        }
        urlLabel = TextView(this).apply {
            text = "Selesaikan gate, lalu ketuk link tujuan"
            textSize = 12f
            setTextColor(textDim)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.MIDDLE
            setLineSpacing(0f, 1.1f)
        }
        top.addView(
            urlLabel,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val closeBtn = Button(this).apply {
            text = "Tutup"
            textSize = 13f
            isAllCaps = false
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(textMain)
            background = box(Color.parseColor("#1F2937"), Color.parseColor("#334155"), 10)
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { finish() }
        }
        top.addView(closeBtn, LinearLayout.LayoutParams(dp(72), dp(38)))
        root.addView(top)

        webView = WebView(this).apply {
            setBackgroundColor(bg)
        }
        root.addView(
            webView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )

        setContentView(root)
        root.setOnApplyWindowInsetsListener { v, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
                topInset = bars.top
                bottomInset = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                topInset = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottomInset = insets.systemWindowInsetBottom
            }
            v.setPadding(0, topInset, 0, bottomInset)
            insets
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            userAgentString = Resolver.UA
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = true
            mediaPlaybackRequiresUserGesture = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
        }
        webView.addJavascriptInterface(Bridge(), "BypassAndroid")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                if (request == null || !request.isForMainFrame) return false
                return intercept(request.url.toString())
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != null) urlLabel.text = url
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url != null) urlLabel.text = url
                view?.evaluateJavascript(HOOK_JS, null)
            }
        }
        webView.loadUrl(startUrl)
    }

    private fun isBlocked(h: String): Boolean =
        Resolver.hostIn(h, Resolver.IGNORE_HOSTS) || Resolver.hostIn(h, Resolver.SOCIAL)

    private fun isGatePage(host: String): Boolean {
        if (Resolver.isGateHost(host)) return true
        if (gateHost.isEmpty()) return false
        if (host == gateHost || host.endsWith(".$gateHost")) return true
        return gateHost.endsWith(".$host") && host.count { it == '.' } >= 1
    }

    // Returns true when WebView should not load the URL.
    private fun intercept(raw: String): Boolean {
        if (finished) return true
        val scheme = android.net.Uri.parse(raw).scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") return true
        val clean = Resolver.unwrapRedirector(raw)
        val h = Resolver.hostOf(clean)
        if (h.isEmpty()) return true
        if (isGatePage(h)) return false
        if (isBlocked(h)) return true
        finishWith(clean)
        return true
    }

    private fun finishWith(url: String) {
        if (finished) return
        val clean = Resolver.unwrapRedirector(url)
        val h = Resolver.hostOf(clean)
        if (h.isEmpty() || isGatePage(h) || isBlocked(h)) return
        if (clean == startUrl) return
        finished = true
        Toast.makeText(this, "Link ditemukan", Toast.LENGTH_SHORT).show()
        setResult(RESULT_OK, Intent().putExtra(EXTRA_RESULT, clean))
        finish()
    }

    private inner class Bridge {
        @JavascriptInterface
        fun found(raw: String?) {
            if (raw.isNullOrBlank()) return
            if (!raw.startsWith("http://") && !raw.startsWith("https://")) return
            runOnUiThread {
                if (finished) return@runOnUiThread
                finishWith(raw)
            }
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.removeJavascriptInterface("BypassAndroid")
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_RESULT = "result"

        private const val HOOK_JS = """(function(){
if (window.__bypassHooked) return;
window.__bypassHooked = true;
function report(u){
  try {
    if (!u) return;
    var s = String(u);
    if (s.indexOf('http://') === 0 || s.indexOf('https://') === 0) {
      BypassAndroid.found(s);
    }
  } catch(e) {}
}
var origOpen = window.open;
window.open = function(u){ report(u); return origOpen ? origOpen.apply(window, arguments) : null; };
document.addEventListener('submit', function(e){
  var f = e.target;
  if (f && f.action) report(f.action);
}, true);
})();"""
    }
}
