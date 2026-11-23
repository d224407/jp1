package io.github.meiiie.hoctiengnhat

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.IOException
import java.util.Locale

private const val HOST = "appassets.androidplatform.net"
private const val LIGHT_BG = 0xFFF6F5F2.toInt()
private const val DARK_BG = 0xFF121214.toInt()

// Serves files under assets/www with explicit MIME types
private class WwwHandler(private val activity: ComponentActivity) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        val clean = path.trimStart('/').ifEmpty { "index.html" }
        if (clean.contains("..")) return null
        return try {
            val stream = activity.assets.open("www/$clean")
            val mime = mimeOf(clean)
            val enc = if (mime.startsWith("text/") || mime.contains("json") || mime.contains("javascript") || mime.contains("svg")) "utf-8" else null
            WebResourceResponse(mime, enc, stream)
        } catch (e: IOException) {
            null
        }
    }

    private fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html"
        "js", "mjs" -> "text/javascript"
        "css" -> "text/css"
        "json" -> "application/json"
        "webmanifest" -> "application/manifest+json"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "mp3" -> "audio/mpeg"
        "wasm" -> "application/wasm"
        "txt", "md", "tsv" -> "text/plain"
        else -> "application/octet-stream"
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsFailed = false
    private var queued: Triple<Int, String, Float>? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var permRequest: PermissionRequest? = null
    private var injectOnPageStart = true

    private val chooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        fileCallback = null
    }

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val req = permRequest
        permRequest = null
        if (granted) req?.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) else req?.deny()
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val night = isNight()
        root = FrameLayout(this)
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            WindowInsetsCompat.CONSUMED
        }

        web = WebView(this)
        root.addView(web, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        applyTheme(night)

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            setSupportZoom(false)
        }
        // The app themes itself; stop WebView from darkening it a second time
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(web.settings, false)
        }

        val loader = WebViewAssetLoader.Builder()
            .setDomain(HOST)
            .addPathHandler("/", WwwHandler(this))
            .build()

        web.addJavascriptInterface(TtsBridge(), "NekoTTS")
        web.addJavascriptInterface(FileBridge(), "NekoFile")
        web.addJavascriptInterface(UiBridge(), "NekoUi")

        val shim = assets.open("neko-shim.js").bufferedReader().use { it.readText() }
            .replace("__NIGHT__", night.toString())
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, shim, setOf("https://$HOST"))
            injectOnPageStart = false
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.url.host == HOST) return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (_: Exception) {
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                if (injectOnPageStart) view.evaluateJavascript(shim, null)
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val wantsMic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                    if (request.origin.host != HOST || !wantsMic) {
                        request.deny()
                        return@runOnUiThread
                    }
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                    } else {
                        permRequest?.deny()
                        permRequest = request
                        micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    chooser.launch(params.createIntent())
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    callback.onReceiveValue(null)
                    false
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) {
                    web.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        initTts()

        if (savedInstanceState == null) web.loadUrl("https://$HOST/index.html") else web.restoreState(savedInstanceState)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onDestroy() {
        tts?.shutdown()
        tts = null
        root.removeView(web)
        web.destroy()
        super.onDestroy()
    }

    private fun isNight() =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun applyTheme(dark: Boolean) {
        val bg = if (dark) DARK_BG else LIGHT_BG
        root.setBackgroundColor(bg)
        web.setBackgroundColor(bg)
        WindowInsetsControllerCompat(window, root).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }

    // ---- Text to speech ----

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            if (status != TextToSpeech.SUCCESS) {
                ttsFailed = true
                queued?.let { emit(it.first, "error", "synthesis-failed") }
                queued = null
                return@TextToSpeech
            }
            ttsReady = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = emit(utteranceId?.toIntOrNull(), "start", "")
                override fun onDone(utteranceId: String?) = emit(utteranceId?.toIntOrNull(), "end", "")

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = emit(utteranceId?.toIntOrNull(), "error", "synthesis-failed")
                override fun onError(utteranceId: String?, errorCode: Int) =
                    emit(utteranceId?.toIntOrNull(), "error", "synthesis-failed")

                override fun onStop(utteranceId: String?, interrupted: Boolean) =
                    emit(utteranceId?.toIntOrNull(), if (interrupted) "error" else "end", if (interrupted) "interrupted" else "")
            })
            queued?.let { speakNow(it.first, it.second, it.third) }
            queued = null
        }
    }

    private fun speakNow(id: Int, text: String, rate: Float) {
        val t = tts ?: return
        val r = t.setLanguage(Locale.JAPAN)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            emit(id, "error", "language-unavailable")
            return
        }
        t.setSpeechRate(rate.coerceIn(0.3f, 2f))
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id.toString())
    }

    private fun emit(id: Int?, type: String, err: String) {
        if (id == null) return
        runOnUiThread {
            if (!isDestroyed) web.evaluateJavascript("window.__nekoTtsEvt&&__nekoTtsEvt($id,'$type','$err')", null)
        }
    }

    inner class TtsBridge {
        @JavascriptInterface
        fun speak(id: Int, text: String, rate: Double) {
            runOnUiThread {
                when {
                    ttsFailed -> emit(id, "error", "synthesis-failed")
                    !ttsReady -> {
                        queued?.let { emit(it.first, "error", "interrupted") }
                        queued = Triple(id, text, rate.toFloat())
                    }
                    else -> speakNow(id, text, rate.toFloat())
                }
            }
        }

        @JavascriptInterface
        fun cancel() {
            runOnUiThread {
                queued?.let { emit(it.first, "error", "interrupted") }
                queued = null
                tts?.stop()
            }
        }
    }

    // ---- Saving backups to Downloads ----

    inner class FileBridge {
        @JavascriptInterface
        fun save(name: String, mime: String, base64: String) {
            Thread { saveDownload(name, mime, base64) }.start()
        }
    }

    private fun saveDownload(name: String, mime: String, base64: String) {
        try {
            val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "backup.json" }
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safe)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("insert failed")
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IOException("no stream")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
        } catch (_: Exception) {
            runOnUiThread { Toast.makeText(this, R.string.save_failed, Toast.LENGTH_LONG).show() }
        }
    }

    // ---- Status bar follows the in-app theme ----

    inner class UiBridge {
        @JavascriptInterface
        fun theme(dark: Boolean) {
            runOnUiThread { if (!isDestroyed) applyTheme(dark) }
        }
    }
}
