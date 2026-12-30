package com.nexa.browser

import android.app.Activity
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.URLEncoder

class IncognitoActivity : Activity() {
    private var webView: WebView? = null
    private var addressBar: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WebView.setDataDirectorySuffix("nexa_private")
        }
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(19, 22, 30)
        window.navigationBarColor = Color.rgb(19, 22, 30)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 8)
            setBackgroundColor(Color.rgb(19, 22, 30))
        }
        val header = TextView(this).apply {
            text = "◉  Nexa · Tryb incognito"
            textSize = 19f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 8, 4, 14)
        }
        root.addView(header, LinearLayout.LayoutParams(-1, -2))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val input = EditText(this).apply {
            hint = "Wpisz adres lub wyszukaj"
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setBackgroundColor(Color.rgb(42, 48, 61))
            setPadding(16, 8, 16, 8)
        }
        addressBar = input
        row.addView(input, LinearLayout.LayoutParams(0, 52, 1f))
        val go = Button(this).apply {
            text = "Otwórz"
            setOnClickListener { openAddress(input.text.toString()) }
        }
        row.addView(go, LinearLayout.LayoutParams(-2, 52))
        root.addView(row)

        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            if (Build.VERSION.SDK_INT >= 26) settings.safeBrowsingEnabled = true
            webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    if (!url.isNullOrBlank()) input.setText(url)
                }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                    handler.cancel()
                }
            }
            webChromeClient = WebChromeClient()
        }
        webView = web
        CookieManager.getInstance().setAcceptCookie(false)
        web.clearCache(true)
        web.clearHistory()
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))

        val note = TextView(this).apply {
            text = "Tryb prywatny ogranicza zapisywanie danych na tym urządzeniu. Nie ukrywa aktywności przed stronami ani siecią."
            textSize = 11f
            setTextColor(Color.LTGRAY)
            setPadding(4, 10, 4, 6)
        }
        root.addView(note, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) {
                openAddress(input.text.toString())
                true
            } else false
        }
        intent?.getStringExtra("url")?.let { openAddress(it) }
    }

    private fun openAddress(value: String) {
        val text = value.trim()
        if (text.isBlank()) return
        val url = when {
            text.startsWith("https://") || text.startsWith("http://") -> text
            text.matches(Regex("(?i)^[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}(/.*)?$")) -> "https://$text"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(text, "UTF-8")
        }
        webView?.loadUrl(url)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        val web = webView
        if (web?.canGoBack() == true) web.goBack() else finish()
    }

    override fun onDestroy() {
        webView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            clearCache(true)
            removeAllViews()
            destroy()
        }
        webView = null
        CookieManager.getInstance().removeAllCookies(null)
        super.onDestroy()
    }
}
