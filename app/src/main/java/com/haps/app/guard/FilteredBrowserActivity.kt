package com.haps.app.guard

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.haps.app.R
import java.io.ByteArrayInputStream

class FilteredBrowserActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var browser: WebView? = null
    private var warning: View? = null

    private val checkMode = object : Runnable {
        override fun run() {
            if (!mayBrowse()) {
                finish()
                return
            }
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!mayBrowse()) {
            finish()
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF171A21.toInt())
        }
        val toolbar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val address = EditText(this).apply {
            hint = "example.com"
            contentDescription = "آدرس سایت"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFFB5BAC6.toInt())
        }
        val go = Button(this).apply { text = "باز کردن" }
        toolbar.addView(address, LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(go)
        layout.addView(toolbar, -1, -2)
        val content = FrameLayout(this)
        layout.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        val web = WebView(this)
        browser = web
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
        }
        content.addView(web, FrameLayout.LayoutParams(-1, -1))

        fun showBlocked() {
            if (isFinishing || isDestroyed) return
            web.stopLoading()
            if (warning != null) return
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(24), dp(24), dp(24))
                setBackgroundColor(0xFF171A21.toInt())
                isClickable = true
            }
            panel.addView(ImageView(this).apply {
                setImageResource(R.drawable.phoenix_focused)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, dp(100), dp(100))
            panel.addView(TextView(this).apply {
                text = "این آدرس در مرور امن باز نمی‌شود"
                setTextColor(Color.WHITE)
                textSize = 21f
                gravity = Gravity.CENTER
            })
            panel.addView(Button(this).apply {
                text = "وارد کردن آدرس دیگر"
                setOnClickListener {
                    closeWarning(content)
                    address.requestFocus()
                    address.selectAll()
                }
            })
            panel.addView(Button(this).apply {
                text = "خروج از مرور امن"
                setOnClickListener { finish() }
            })
            warning = panel
            content.addView(panel, FrameLayout.LayoutParams(-1, -1))
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (allowed(request.url.toString())) return false
                if (request.isForMainFrame) showBlocked()
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (allowed(request.url.toString())) return null
                if (request.isForMainFrame) handler.post { showBlocked() }
                return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(),
                    ByteArrayInputStream(ByteArray(0)))
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (!allowed(url)) {
                    showBlocked()
                } else if (warning == null) {
                    address.setText(url)
                }
            }
        }

        fun navigate() {
            if (!mayBrowse()) {
                finish()
                return
            }
            val input = address.text.toString().trim()
            val url = if ("://" in input) input else "https://$input"
            if (!allowed(url)) {
                showBlocked()
                return
            }
            closeWarning(content)
            address.clearFocus()
            getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(address.windowToken, 0)
            web.loadUrl(url)
        }

        go.setOnClickListener { navigate() }
        address.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_GO) {
                navigate()
                true
            } else false
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (warning != null) closeWarning(content)
                else if (web.canGoBack()) web.goBack()
                else finish()
            }
        })
        setContentView(layout)
    }

    private fun allowed(url: String): Boolean {
        val host = browserHost(url) ?: return false
        return !BlockedSites.blocked(this, host)
    }

    private fun mayBrowse() = SiteFilter.enabled(this) && !Sleep.active(this) && !FocusLock.active(this)

    private fun closeWarning(content: FrameLayout) {
        warning?.let { content.removeView(it) }
        warning = null
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onResume() {
        super.onResume()
        browser?.onResume()
        handler.post(checkMode)
    }

    override fun onPause() {
        handler.removeCallbacks(checkMode)
        browser?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        browser?.let {
            it.stopLoading()
            (it.parent as? FrameLayout)?.removeView(it)
            it.destroy()
        }
        browser = null
        super.onDestroy()
    }
}