package app.websiter.shell

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.io.ByteArrayInputStream
import java.io.IOException

private const val HOST = "appassets.androidplatform.net"

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var picker: ValueCallback<Array<Uri>>? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        web = WebView(this)
        val root = FrameLayout(this).apply { addView(web) }
        setContentView(root)
        if (Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener { v, insets ->
            val s = insets.getInsets(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime()
            )
            v.setPadding(s.left, s.top, s.right, s.bottom)
            WindowInsets.CONSUMED
        }
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) = asset(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                if (!request.isForMainFrame || url.host == HOST) return false
                if (url.scheme in setOf("http", "https", "mailto", "tel")) {
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, url)) }
                }
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                picker?.onReceiveValue(null)
                picker = callback
                val opened = runCatching { startActivityForResult(params.createIntent(), 1) }.isSuccess
                if (!opened) picker = null
                return opened
            }
        }
        web.loadUrl("https://$HOST/")
    }

    /** Serves assets/www as a real https site, so absolute paths and fetch() work. */
    private fun asset(url: Uri): WebResourceResponse? {
        if (url.host != HOST) return null
        var path = url.path.orEmpty().trimStart('/')
        if (path.isEmpty() || path.endsWith("/")) path += "index.html"
        val isRoute = '.' !in path.substringAfterLast('/')
        val candidates = if (isRoute) listOf(path, "$path.html", "$path/index.html", "index.html") else listOf(path)
        for (file in candidates) {
            try {
                val type = mime(file)
                val text = type.startsWith("text/") || type.endsWith("javascript") || type.endsWith("json") || type.endsWith("xml")
                return WebResourceResponse(type, if (text) "utf-8" else null, assets.open("www/$file"))
            } catch (_: IOException) {
            }
        }
        return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }

    private fun mime(file: String) = when (val ext = file.substringAfterLast('.', "").lowercase()) {
        "js", "mjs" -> "text/javascript"
        "json", "map" -> "application/json"
        "wasm" -> "application/wasm"
        "svg" -> "image/svg+xml"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        picker?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data))
        picker = null
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
